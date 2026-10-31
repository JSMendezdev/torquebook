package com.torquebook.security;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * Tells Spring Security how to look a user up. It loads the stored account; Spring Security
 * itself then compares the typed password to the stored hash.
 */
@Service
public class DbUserDetailsService implements UserDetailsService {

    private final AppUserRepository users;

    // Constructor injection: Spring creates the repository and passes it in.
    public DbUserDetailsService(AppUserRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        AppUser u = users.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Unknown user"));
        return User.withUsername(u.getUsername())
                .password(u.getPasswordHash())
                .roles(u.getRole().name()) // becomes authority ROLE_ADMINISTRATOR etc.
                .disabled(!u.isEnabled())
                .build();
    }
}
