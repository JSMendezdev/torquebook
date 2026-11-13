package com.torquebook.web;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import java.security.Principal;
import org.springframework.stereotype.Component;

/** Loads the logged-in user's stored account. Role and scope always come from here. */
@Component
public class CurrentUser {

    private final AppUserRepository users;

    public CurrentUser(AppUserRepository users) {
        this.users = users;
    }

    public AppUser require(Principal principal) {
        return users.findByUsername(principal.getName()).orElseThrow();
    }
}
