package com.torquebook.security;

/** Names of the values TorqueBook keeps in a login session. */
public final class SessionKeys {

    /**
     * The account's "credentials version" as it was when this session logged in. The stored
     * number goes up every time the password changes, so a session that still carries an
     * older number was opened with a password that is no longer valid.
     */
    public static final String CREDENTIALS_VERSION = "torquebook.credentialsVersion";

    private SessionKeys() {}
}
