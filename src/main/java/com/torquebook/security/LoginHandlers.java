package com.torquebook.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;

/**
 * What happens after a login attempt (security review C1). Spring Security calls these after it
 * has checked the password. They count failures for LoginAttempts and then do what the login
 * page did before: success goes to the dashboard, failure back to /login?error.
 */
public final class LoginHandlers {

    private LoginHandlers() {}

    /** Wrong password or unknown username: count it. A refusal because of a lock is not counted. */
    public static class CountingFailureHandler extends SimpleUrlAuthenticationFailureHandler {
        private final LoginAttempts attempts;

        public CountingFailureHandler(LoginAttempts attempts) {
            super("/login?error");
            this.attempts = attempts;
        }

        @Override
        public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                            AuthenticationException exception) throws IOException, ServletException {
            if (exception instanceof BadCredentialsException) {
                attempts.recordFailure(request.getParameter("username"));
            }
            super.onAuthenticationFailure(request, response, exception);
        }
    }

    /** A successful login clears the count, then always goes to the dashboard. */
    public static class ResettingSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {
        private final LoginAttempts attempts;

        public ResettingSuccessHandler(LoginAttempts attempts) {
            super("/dashboard");
            setAlwaysUseDefaultTargetUrl(true);
            this.attempts = attempts;
        }

        @Override
        public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                            Authentication authentication) throws IOException, ServletException {
            attempts.recordSuccess(authentication.getName());
            super.onAuthenticationSuccess(request, response, authentication);
        }
    }
}
