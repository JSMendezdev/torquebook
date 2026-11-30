package com.torquebook.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The 500 page shows no technical detail. Error pages are drawn by the real web server, not by
 * the simulated browser the other page tests use (see the Step 4 notes in REQUIREMENTS.md), so
 * this test starts the application on a free port and talks to it over real HTTP, logging in
 * as a demo user first. A route that exists only in this test throws an exception.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(ServerErrorPageTests.Boom.class)
class ServerErrorPageTests {

    /** A test-only page that always fails, with a message an attacker would love to read. */
    @TestConfiguration
    @RestController
    static class Boom {
        @PreAuthorize("isAuthenticated()")
        @GetMapping("/test-only/boom")
        String boom() {
            throw new IllegalStateException("SECRET-DETAIL select * from app_user");
        }
    }

    @Value("${local.server.port}") int port;

    private HttpClient http;
    private String base;

    /** A browser-like client with its own cookie jar, logged in as the demo Administrator. */
    private void logIn() throws Exception {
        http = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        base = "http://localhost:" + port;
        String loginPage = http.send(HttpRequest.newBuilder(URI.create(base + "/login")).build(),
                HttpResponse.BodyHandlers.ofString()).body();
        Matcher token = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(loginPage);
        assertThat(token.find()).isTrue();
        String form = "username=demo.admin&password=demo-only-admin-pw&_csrf="
                + URLEncoder.encode(token.group(1), StandardCharsets.UTF_8);
        http.send(HttpRequest.newBuilder(URI.create(base + "/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.discarding());
    }

    private HttpResponse<String> getPage(String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create(base + path)).header("Accept", "text/html").build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void anUnexpectedErrorShowsTheFriendlyPageAndNoDetail() throws Exception {
        logIn();
        HttpResponse<String> page = http.send(HttpRequest.newBuilder(URI.create(base + "/test-only/boom"))
                .header("Accept", "text/html").build(), HttpResponse.BodyHandlers.ofString());

        assertThat(page.statusCode()).isEqualTo(500);
        assertThat(page.body())
                .contains("500 - Something went wrong")
                .contains("href=\"/dashboard\"")
                .contains("Log out")                       // the shared header is there
                .doesNotContain("SECRET-DETAIL")
                .doesNotContain("IllegalStateException")
                .doesNotContain("Whitelabel")
                .doesNotContain("at com.torquebook");
    }

    /** Security review B5: other error codes get our own page too, not Spring's "Whitelabel" page. */
    @Test
    void otherErrorsShowOurGenericPageWithNoFrameworkDetail() throws Exception {
        logIn();
        HttpResponse<String> badRequest = getPage("/tasks?page=abc");           // not a number: 400
        assertThat(badRequest.statusCode()).isEqualTo(400);
        assertThat(badRequest.body()).contains("<span>400</span> - Request not completed").contains("Log out")
                .doesNotContain("Whitelabel").doesNotContain("Exception").doesNotContain("NumberFormat");
        HttpResponse<String> wrongMethod = http.send(HttpRequest.newBuilder(URI.create(base + "/history/1"))
                .header("Accept", "text/html").method("PUT", HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(wrongMethod.statusCode()).isIn(403, 405);   // PUT has no CSRF token, so 403 may come first
        assertThat(wrongMethod.body()).doesNotContain("Whitelabel");
    }

    /** Security review B5: every page, including error pages, carries the security headers. */
    @Test
    void pagesCarryTheSecurityHeaders() throws Exception {
        logIn();
        for (String path : new String[] {"/dashboard", "/login", "/test-only/boom", "/no-such-page"}) {
            HttpResponse<String> page = getPage(path);
            assertThat(page.headers().firstValue("Content-Security-Policy")).as(path)
                    .hasValueSatisfying(v -> assertThat(v).contains("script-src 'none'").contains("frame-ancestors 'none'"));
            assertThat(page.headers().firstValue("X-Content-Type-Options")).as(path).contains("nosniff");
            assertThat(page.headers().firstValue("X-Frame-Options")).as(path).contains("DENY");
            assertThat(page.headers().firstValue("Referrer-Policy")).as(path).contains("same-origin");
        }
    }
}
