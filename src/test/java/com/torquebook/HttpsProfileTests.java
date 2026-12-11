package com.torquebook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * The "https" profile on a real network port: the test makes a certificate the same way
 * make-certificate.sh does (the JDK's keytool), starts the application with it, and talks to
 * it over a real encrypted connection.
 */
class HttpsProfileTests {

    /** Obviously fake, made for this test only; the keystore is deleted with the temp folder. */
    private static final String STORE_PASSWORD = "test-only-keystore-pw";

    @TempDir static Path dir;
    static Path store;

    @BeforeAll
    static void makeACertificate() throws Exception {
        store = dir.resolve("test.p12");
        Path keytool = Path.of(System.getProperty("java.home"), "bin", "keytool");
        ProcessBuilder pb = new ProcessBuilder(keytool.toString(), "-genkeypair", "-alias", "torquebook",
                "-keyalg", "RSA", "-keysize", "2048", "-validity", "2", "-storetype", "PKCS12",
                "-keystore", store.toString(), "-storepass:env", "STORE_PW",
                "-dname", "CN=localhost", "-ext", "SAN=dns:localhost,ip:127.0.0.1");
        pb.environment().put("STORE_PW", STORE_PASSWORD);
        Process p = pb.redirectErrorStream(true).start();
        String output = new String(p.getInputStream().readAllBytes());
        assertThat(p.waitFor(60, TimeUnit.SECONDS)).isTrue();
        assertThat(p.exitValue()).as(output).isZero();
    }

    private ConfigurableApplicationContext start(String keystore, String password) {
        return new SpringApplicationBuilder(TorqueBookApplication.class).run(
                "--spring.profiles.active=dev,https", "--server.port=0", "--spring.main.banner-mode=off",
                "--TORQUEBOOK_KEYSTORE=" + keystore, "--TORQUEBOOK_KEYSTORE_PASSWORD=" + password);
    }

    /** A client that trusts exactly the test certificate, as a browser would after "continue". */
    private HttpClient clientTrustingTheTestCertificate() throws Exception {
        KeyStore keys = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(store)) {
            keys.load(in, STORE_PASSWORD.toCharArray());
        }
        KeyStore trusted = KeyStore.getInstance(KeyStore.getDefaultType());
        trusted.load(null, null);
        trusted.setCertificateEntry("torquebook", keys.getCertificate("torquebook"));
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(trusted);
        SSLContext ssl = SSLContext.getInstance("TLS");
        ssl.init(null, tmf.getTrustManagers(), null);
        return HttpClient.newBuilder().sslContext(ssl).followRedirects(HttpClient.Redirect.NEVER).build();
    }

    @Test
    void pagesAreServedOverHttpsWithASecureCookieAndTheHstsHeader() throws Exception {
        try (ConfigurableApplicationContext app = start(store.toString(), STORE_PASSWORD)) {
            String port = app.getEnvironment().getProperty("local.server.port");
            HttpClient client = clientTrustingTheTestCertificate();

            HttpResponse<String> login = client.send(
                    HttpRequest.newBuilder(URI.create("https://localhost:" + port + "/login")).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(login.statusCode()).isEqualTo(200);
            assertThat(login.body()).contains("TorqueBook");
            assertThat(login.headers().firstValue("Strict-Transport-Security")).isPresent();
            String cookie = login.headers().firstValue("Set-Cookie").orElseThrow();
            assertThat(cookie).contains("JSESSIONID").contains("Secure").contains("HttpOnly").contains("SameSite=Lax");

            // The same port does not answer plain, unencrypted HTTP with a page.
            HttpResponse<String> plain = null;
            try {
                plain = HttpClient.newHttpClient().send(
                        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/login")).build(),
                        HttpResponse.BodyHandlers.ofString());
            } catch (java.io.IOException expected) {
                // connection refused or reset: also fine
            }
            if (plain != null) {
                assertThat(plain.statusCode()).isEqualTo(400);
                assertThat(plain.body()).doesNotContain("csrf");
            }
        }
    }

    @Test
    void withoutTheHttpsProfileTheCookieIsNotMarkedSecure() throws Exception {
        // Otherwise the plain-HTTP demo could not keep anyone logged in.
        try (ConfigurableApplicationContext app = new SpringApplicationBuilder(TorqueBookApplication.class)
                .run("--spring.profiles.active=dev", "--server.port=0", "--spring.main.banner-mode=off")) {
            String port = app.getEnvironment().getProperty("local.server.port");
            HttpResponse<String> login = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/login")).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(login.headers().firstValue("Set-Cookie").orElseThrow()).doesNotContain("Secure");
            assertThat(login.headers().firstValue("Strict-Transport-Security")).isEmpty();
        }
    }

    @Test
    void aMissingKeystorePasswordStopsTheStartWithAClearMessage() {
        assertThatThrownBy(() -> start(store.toString(), "").close())
                .hasStackTraceContaining("TORQUEBOOK_KEYSTORE_PASSWORD is not set");
    }

    @Test
    void aMissingCertificateFileStopsTheStartWithAClearMessage() {
        assertThatThrownBy(() -> start(dir.resolve("nothing-here.p12").toString(), STORE_PASSWORD).close())
                .hasStackTraceContaining("make-certificate.sh");
    }

    @Test
    void aWrongKeystorePasswordDoesNotStart() {
        assertThatThrownBy(() -> start(store.toString(), "not-the-password").close()).isInstanceOf(Exception.class);
    }
}
