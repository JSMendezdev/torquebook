package com.torquebook.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Runs just before Spring Security checks a submitted login form. If the sender's address has
 * used up its failed logins (LoginAddressLimit), the attempt is answered like any wrong
 * password, WITHOUT looking at the username or password at all. A filter is code that sees
 * every request before the controllers do, like a guard at the door.
 */
public class LoginAddressFilter extends OncePerRequestFilter {

    private final LoginAddressLimit limit;

    public LoginAddressFilter(LoginAddressLimit limit) {
        this.limit = limit;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if ("POST".equals(request.getMethod()) && "/login".equals(path) && limit.isBlocked(request.getRemoteAddr())) {
            response.sendRedirect(request.getContextPath() + "/login?error");
            return;
        }
        chain.doFilter(request, response);
    }
}
