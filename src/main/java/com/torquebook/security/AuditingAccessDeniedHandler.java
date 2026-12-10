package com.torquebook.security;

import com.torquebook.audit.AuditLog;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.csrf.CsrfException;

/**
 * Step 14: Spring Security calls this whenever a logged-in user is refused (HTTP 403), whether
 * the refusal came from a URL rule, a PreAuthorize annotation or a service's own check. It
 * writes one audit line and then answers exactly as before (Spring's own handler sends the 403).
 *
 * A missing or stale form token (CSRF) also ends here. That is usually just an expired
 * session, not somebody trying a forbidden page, so it is not logged.
 * Only the method and path are logged, never the query string or form fields.
 */
public class AuditingAccessDeniedHandler implements AccessDeniedHandler {

    private final AccessDeniedHandler usual = new AccessDeniedHandlerImpl();
    private final AuditLog audit;

    public AuditingAccessDeniedHandler(AuditLog audit) {
        this.audit = audit;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException denied)
            throws IOException, ServletException {
        Authentication who = SecurityContextHolder.getContext().getAuthentication();
        if (who != null && !(denied instanceof CsrfException)) {
            try {
                audit.accessDenied(who.getName(), request.getMethod() + " " + request.getRequestURI());
            } catch (RuntimeException e) {
                // The refusal itself must never fail because the log could not be written.
            }
        }
        usual.handle(request, response, denied);
    }
}
