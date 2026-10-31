package com.torquebook.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Placeholder so the enforcement can be seen. Real user management comes later. */
@Controller
public class AdminPlaceholderController {

    // The backend checks the MANAGE_USERS authority, which was built from the stored role.
    @PreAuthorize("hasAuthority('MANAGE_USERS')")
    @GetMapping("/admin/placeholder")
    String placeholder() {
        return "admin-placeholder";
    }
}
