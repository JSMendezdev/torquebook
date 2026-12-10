package com.torquebook.security;

import com.torquebook.audit.AuditLog;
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
        private final AuditLog audit;

        public CountingFailureHandler(LoginAttempts attempts, AuditLog audit) {
            super("/login?error");
            this.attempts = attempts;
            this.audit = audit;
        }

        @Override
        public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                            AuthenticationException exception) throws IOException, ServletException {
            if (exception instanceof BadCredentialsException) {
                attempts.recordFailure(request.getParameter("username"));
                audit.loginFailed(request.getParameter("username"));   // Step 14
            }
            super.onAuthenticationFailure(request, response, exception);
        }
    }

    /** A successful login clears the count, then always goes to the dashboard. */
    public static class ResettingSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {
        private final LoginAttempts attempts;
        private final AuditLog audit;

        public ResettingSuccessHandler(LoginAttempts attempts, AuditLog audit) {
            super("/dashboard");
            setAlwaysUseDefaultTargetUrl(true);
            this.attempts = attempts;
            this.audit = audit;
        }

        @Override
        public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                            Authentication authentication) throws IOException, ServletException {
            attempts.recordSuccess(authentication.getName());
            audit.loginSucceeded(authentication.getName());   // Step 14
            super.onAuthenticationSuccess(request, response, authentication);
        }
    }
}
