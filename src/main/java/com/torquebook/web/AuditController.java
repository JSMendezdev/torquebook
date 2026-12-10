package com.torquebook.web;

import com.torquebook.audit.AuditLog;
import com.torquebook.domain.AuditAction;
import com.torquebook.org.SearchText;
import java.security.Principal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Step 14: the audit log page. Administrator only; read-only (there is nothing to submit). */
@Controller
public class AuditController {

    private final AuditLog audit;
    private final CurrentUser currentUser;

    public AuditController(AuditLog audit, CurrentUser currentUser) {
        this.audit = audit;
        this.currentUser = currentUser;
    }

    @PreAuthorize("hasAuthority('VIEW_AUDIT_LOG')")
    @GetMapping("/admin/audit")
    String list(@RequestParam(defaultValue = "") String q,
                @RequestParam(defaultValue = "") String action,
                @RequestParam(defaultValue = "0") int page,
                Principal principal, Model model) {
        AuditAction chosen = null;   // anything that is not a real action name means "every kind"
        for (AuditAction a : AuditAction.values()) {
            if (a.name().equals(action)) chosen = a;
        }
        model.addAttribute("page", audit.list(currentUser.require(principal), q, chosen, page));
        model.addAttribute("q", SearchText.clean(q));
        model.addAttribute("action", chosen == null ? "" : chosen.name());
        model.addAttribute("actions", AuditAction.values());
        return "audit-log";
    }
}
