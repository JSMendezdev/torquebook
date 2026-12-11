package com.torquebook.web;

import jakarta.servlet.http.HttpSession;
import com.torquebook.security.SessionKeys;
import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Runs before every controller and compares the login session with the STORED account
 * (security review A4). A session is a copy made at login; without this check a disabled
 * person, or one whose role was changed, would keep their old access until they logged out.
 *
 *   - Account gone, disabled, or its role no longer the one the session was built with:
 *     the session is ended and the browser goes to the login page.
 *   - Password still a temporary one: every page leads to "change password" until it is replaced.
 *
 * It costs one small indexed query per request. An interceptor is to Spring MVC what a
 * decorator around every controller method would be: code that runs first and may stop the call.
 */
@Component
public class AccountStateInterceptor implements HandlerInterceptor {

    static final String PASSWORD_PAGE = "/account/password";

    private final AppUserRepository users;

    public AccountStateInterceptor(AppUserRepository users) {
        this.users = users;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return true; // not logged in: Spring Security already decides what they may open
        }
        AppUser account = users.findByUsername(auth.getName()).orElse(null);
        if (account == null || !account.isEnabled() || !sessionHasRole(auth, account)
                || !sessionHasCurrentPassword(request, account)) {
            new SecurityContextLogoutHandler().logout(request, response, auth);
            response.sendRedirect(request.getContextPath() + "/login?changed");
            return false;
        }
        // The path inside the application, e.g. "/tasks/5" (the context path is "" unless configured).
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (account.isMustChangePassword() && !PASSWORD_PAGE.equals(path)) {
            response.sendRedirect(request.getContextPath() + PASSWORD_PAGE);
            return false;
        }
        return true;
    }

    /**
     * False when the password was changed after this session logged in (by the person
     * themselves in another browser, or by an Administrator's reset). A session that carries
     * no number yet takes the current one; real logins always carry one (LoginHandlers).
     */
    private static boolean sessionHasCurrentPassword(HttpServletRequest request, AppUser account) {
        HttpSession session = request.getSession();
        Object seen = session.getAttribute(SessionKeys.CREDENTIALS_VERSION);
        if (seen == null) {
            session.setAttribute(SessionKeys.CREDENTIALS_VERSION, account.getCredentialsVersion());
            return true;
        }
        return seen.equals(account.getCredentialsVersion());
    }

    private static boolean sessionHasRole(Authentication auth, AppUser account) {
        String stored = "ROLE_" + account.getRole().name();
        return auth.getAuthorities().stream().anyMatch(a -> stored.equals(a.getAuthority()));
    }
}
