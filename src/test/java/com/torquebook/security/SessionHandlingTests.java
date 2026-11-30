package com.torquebook.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Security review B6 and C3: the session cookie and logout, checked against the real server
 * over HTTP, reading the Set-Cookie headers by hand like a browser would. (The simulated
 * browser used by the other tests does not produce real cookies.)
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SessionHandlingTests {

    @Value("${local.server.port}") int port;

    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

    private String base() {
        return "http://localhost:" + port;
    }

    /** The JSESSIONID=... cookie a response sets, with all its attributes, if any. */
    private static Optional<String> sessionCookie(HttpResponse<?> response) {
        List<String> cookies = response.headers().allValues("Set-Cookie");
        return cookies.stream().filter(c -> c.startsWith("JSESSIONID=")).findFirst();
    }

    private static String idOf(String setCookie) {
        return setCookie.substring("JSESSIONID=".length(), setCookie.indexOf(';'));
    }

    private static String csrfToken(String html) {
        Matcher m = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(html);
        assertThat(m.find()).as("page has a CSRF token").isTrue();
        return m.group(1);
    }

    private HttpResponse<String> get(String path, String sessionId) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base() + path)).header("Accept", "text/html");
        if (sessionId != null) b.header("Cookie", "JSESSIONID=" + sessionId);
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, String sessionId, String form) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create(base() + path))
                .header("Cookie", "JSESSIONID=" + sessionId)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    /** Logs in as demo.supervisor; returns {session id before login, session id after login, login response}. */
    private Object[] logIn() throws Exception {
        HttpResponse<String> loginPage = get("/login", null);
        String before = idOf(sessionCookie(loginPage).orElseThrow());
        HttpResponse<String> login = post("/login", before, "username=demo.supervisor&password="
                + enc("demo-only-supervisor-pw") + "&_csrf=" + enc(csrfToken(loginPage.body())));
        assertThat(login.headers().firstValue("Location")).hasValueSatisfying(l -> assertThat(l).endsWith("/dashboard"));
        String after = idOf(sessionCookie(login).orElseThrow());
        return new Object[] {before, after, login};
    }

    // ================= B6: the cookie's settings =================

    @Test
    void theSessionCookieIsHttpOnlyAndSameSiteLax() throws Exception {
        @SuppressWarnings("unchecked")
        HttpResponse<String> login = (HttpResponse<String>) logIn()[2];
        String cookie = sessionCookie(login).orElseThrow();
        assertThat(cookie).containsIgnoringCase("HttpOnly").containsIgnoringCase("SameSite=Lax");
    }

    // ================= C3: session fixation and logout =================

    @Test
    void loggingInGivesANewSessionIdSoAPlantedIdIsUseless() throws Exception {
        Object[] ids = logIn();
        String before = (String) ids[0];
        String after = (String) ids[1];
        assertThat(after).isNotEqualTo(before);
        assertThat(get("/dashboard", after).statusCode()).isEqualTo(200);
        // An attacker who planted (or saw) the pre-login id gets nothing from it.
        assertThat(get("/dashboard", before).statusCode()).isEqualTo(302);
    }

    @Test
    void logoutEndsTheSessionOnTheServerAndDeletesTheCookie() throws Exception {
        String session = (String) logIn()[1];
        HttpResponse<String> dashboard = get("/dashboard", session);
        assertThat(dashboard.statusCode()).isEqualTo(200);
        HttpResponse<String> logout = post("/logout", session, "_csrf=" + enc(csrfToken(dashboard.body())));
        assertThat(logout.statusCode()).isEqualTo(302);
        assertThat(logout.headers().firstValue("Location")).hasValueSatisfying(l -> assertThat(l).endsWith("/login?logout"));
        // The browser is told to delete the cookie: empty value, expiry date in the past (1970).
        assertThat(sessionCookie(logout)).hasValueSatisfying(c -> assertThat(c).startsWith("JSESSIONID=;")
                .satisfiesAnyOf(v -> assertThat(v).containsIgnoringCase("Max-Age=0"),
                        v -> assertThat(v).contains("1970")));
        // Even if someone kept a copy of the cookie, the session is gone on the server.
        HttpResponse<String> replay = get("/dashboard", session);
        assertThat(replay.statusCode()).isEqualTo(302);
        assertThat(replay.headers().firstValue("Location")).hasValueSatisfying(l -> assertThat(l).endsWith("/login"));
    }

    @Test
    void logoutWithoutTheCsrfTokenIsRefused() throws Exception {
        String session = (String) logIn()[1];
        assertThat(post("/logout", session, "").statusCode()).isEqualTo(403);
        assertThat(get("/dashboard", session).statusCode()).isEqualTo(200);   // still logged in
    }

    @Test
    void logoutByASimpleLinkDoesNotWork() throws Exception {
        String session = (String) logIn()[1];
        get("/logout", session);                                             // a GET, as an <img> tag on another site could send
        assertThat(get("/dashboard", session).statusCode()).isEqualTo(200);
    }
}
