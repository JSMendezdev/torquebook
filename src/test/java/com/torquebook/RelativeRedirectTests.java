package com.torquebook;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * Security review 2, S7: a redirect must not repeat whatever the request's Host header says.
 * This needs the real web server (the redirect is written by Tomcat), so the test starts the
 * application on a free port and sends a hand-written request with a forged Host header.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RelativeRedirectTests {

    @LocalServerPort int port;

    @Test
    void aForgedHostHeaderDoesNotEndUpInTheRedirect() throws Exception {
        String response;
        try (Socket socket = new Socket("127.0.0.1", port)) {
            OutputStream out = socket.getOutputStream();
            out.write("GET /dashboard HTTP/1.1\r\nHost: evil.example\r\nConnection: close\r\n\r\n"
                    .getBytes(StandardCharsets.US_ASCII));
            out.flush();
            InputStream in = socket.getInputStream();
            response = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        }
        assertThat(response).startsWith("HTTP/1.1 302");
        assertThat(response).contains("Location: /login");
        assertThat(response).doesNotContain("evil.example");
    }
}
