package com.torquebook.accounts;

/**
 * One account made by an import, with the temporary password the Administrator must pass on.
 * The password exists in this object only until the result page has been shown; the database
 * holds just its BCrypt hash.
 */
public record ImportedUser(String username, String displayName, String role, String place, String temporaryPassword) {
}
