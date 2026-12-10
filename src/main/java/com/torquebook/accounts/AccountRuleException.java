package com.torquebook.accounts;

/** An account rule was broken (role and placement, passwords, own account); the message is shown to the user. */
public class AccountRuleException extends RuntimeException {
    public AccountRuleException(String message) { super(message); }
}
