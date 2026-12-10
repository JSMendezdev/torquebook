package com.torquebook.security;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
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
    private final LoginAttempts attempts;

    // Constructor injection: Spring creates the repository and passes it in.
    public DbUserDetailsService(AppUserRepository users, LoginAttempts attempts) {
        this.users = users;
        this.attempts = attempts;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        // Usernames are stored trimmed and in lower case, so "Demo.Admin " logs in as demo.admin.
        String typed = username == null ? "" : username.strip().toLowerCase(java.util.Locale.ROOT);
        AppUser u = users.findByUsername(typed)
                .orElseThrow(() -> new UsernameNotFoundException("Unknown user"));
        // Authorities come only from the stored role: ROLE_<role> plus one per permission.
        List<GrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
        for (Permission p : RolePermissions.forRole(u.getRole())) {
            authorities.add(new SimpleGrantedAuthority(p.name()));
        }
        return User.withUsername(u.getUsername())
                .password(u.getPasswordHash())
                .authorities(authorities)
                .disabled(!u.isEnabled())
                // Locked after too many failed logins (security review C1). Spring Security checks
                // this BEFORE the password, so a locked account cannot be used to test passwords.
                .accountLocked(attempts.isLocked(username))
                .build();
    }
}
