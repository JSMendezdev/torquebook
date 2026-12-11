package com.torquebook.accounts;

import java.security.SecureRandom;

/**
 * Makes random temporary passwords for imported accounts. SecureRandom is the random source
 * meant for secrets (java.util.Random is predictable). 14 characters from 31 possible ones is
 * about 69 bits: far beyond guessing, and the login lock allows only a few tries anyway.
 * Letters and digits that look alike (l, i, o, 0, 1) are left out, because these passwords
 * are read from a list and typed by hand.
 */
public final class TemporaryPasswords {

    static final String ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";
    static final int LENGTH = 14;

    private static final SecureRandom RANDOM = new SecureRandom();

    private TemporaryPasswords() {}

    public static String generate() {
        StringBuilder sb = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
