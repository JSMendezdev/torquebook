package com.torquebook.accounts;

/** What the user form sends, exactly as typed. The role is text until the service checks it. */
public record UserInput(String username, String displayName, String role, Long departmentId, Long workCenterId) {
}
