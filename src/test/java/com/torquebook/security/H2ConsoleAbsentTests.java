package com.torquebook.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Security review B2: the H2 console (a web page that runs any SQL) is not part of the app.
 * The library is not on the classpath, and the usual address is an ordinary 404, even for the
 * Administrator.
 */
@SpringBootTest
@AutoConfigureMockMvc
class H2ConsoleAbsentTests {

    @Autowired MockMvc mvc;

    @Test
    void theConsoleLibraryIsNotOnTheClasspath() {
        // The class that switches the console on in Spring Boot 4 (from spring-boot-h2console 4.1.2).
        assertThat(isPresent("org.springframework.boot.h2console.autoconfigure.H2ConsoleAutoConfiguration")).isFalse();
    }

    @Test
    @WithUserDetails("demo.admin")
    void theConsoleAddressIsNotFound() throws Exception {
        mvc.perform(get("/h2-console")).andExpect(status().isNotFound());
        mvc.perform(get("/h2-console/login.jsp")).andExpect(status().isNotFound());
    }

    private static boolean isPresent(String className) {
        try {
            Class.forName(className);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
}
