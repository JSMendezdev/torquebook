package com.torquebook.web;

import com.torquebook.accounts.UserInput;
import com.torquebook.domain.AppUser;

/** What the user form shows and sends back, as typed. The password is never part of it. */
public record UserForm(String username, String displayName, String role, Long departmentId, Long workCenterId) {

    public static UserForm blank() {
        return new UserForm("", "", "TECHNICIAN", null, null);
    }

    public static UserForm of(AppUser u) {
        // For a Supervisor or Technician only the work center is shown as chosen; the
        // department follows from it.
        boolean byWorkCenter = u.getWorkCenter() != null;
        return new UserForm(u.getUsername(), u.getDisplayName(), u.getRole().name(),
                byWorkCenter || u.getDepartment() == null ? null : u.getDepartment().getId(),
                byWorkCenter ? u.getWorkCenter().getId() : null);
    }

    public UserInput toInput() {
        return new UserInput(username, displayName, role, departmentId, workCenterId);
    }
}
