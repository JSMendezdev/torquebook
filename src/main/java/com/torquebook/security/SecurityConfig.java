package com.torquebook.security;

import com.torquebook.domain.AppUserRepository;
import com.torquebook.audit.AuditLog;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.CrossOriginOpenerPolicyHeaderWriter.CrossOriginOpenerPolicy;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;

/** The "bouncer": every web request passes through this filter chain before any controller. */
@Configuration
@EnableMethodSecurity // turns on @PreAuthorize checks on controller methods
public class SecurityConfig {

    /**
     * Content-Security-Policy (security review B5): tells the browser what a page may load.
     * TorqueBook has no JavaScript at all, so scripts are forbidden outright. Even if an escaping
     * bug ever let HTML into a page, the browser would refuse to run any script in it.
     * Styles come only from this server (static/css/app.css). Inline styles are forbidden too
     * (security review 2, S5): no template uses one, and a test keeps it that way. Nothing else
     * from outside, and no other site may frame our pages or receive our forms.
     */
    static final String CONTENT_SECURITY_POLICY = "default-src 'self'; script-src 'none'; object-src 'none';"
            + " style-src 'self'; img-src 'self'; base-uri 'none'; form-action 'self';"
            + " frame-ancestors 'none'";

    static final String PERMISSIONS_POLICY = "camera=(), microphone=(), geolocation=(), payment=(), usb=()";

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, LoginAttempts attempts, AuditLog audit,
                                   AppUserRepository users, LoginAddressLimit addresses) throws Exception {
        http
            // Spring Security's default headers (no framing, no MIME sniffing, no caching) stay on;
            // these two are added (security review B5).
            .headers(headers -> headers
                .contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY))
                .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.SAME_ORIGIN))
                // Security review 2, S5. Permissions-Policy: these pages never need the camera,
                // microphone, location or payment features, so the browser is told to refuse them.
                // Cross-Origin-Opener-Policy: a page from another site that opens TorqueBook in a
                // new window gets no handle on that window.
                .permissionsPolicyHeader(permissions -> permissions.policy(PERMISSIONS_POLICY))
                .crossOriginOpenerPolicy(opener -> opener.policy(CrossOriginOpenerPolicy.SAME_ORIGIN)))
            // Refuse logins from an address that has failed too often, before the password check (S1).
            .addFilterBefore(new LoginAddressFilter(addresses), UsernamePasswordAuthenticationFilter.class)
            .authorizeHttpRequests(auth -> auth
                // The stylesheet is public: the login page needs it before anyone is logged in.
                .requestMatchers("/login", "/error", "/css/**").permitAll()
                .anyRequest().authenticated())
            .formLogin(form -> form
                .loginPage("/login")
                // Count failed logins and lock a username after too many (security review C1).
                .successHandler(new LoginHandlers.ResettingSuccessHandler(attempts, audit, users))
                .failureHandler(new LoginHandlers.CountingFailureHandler(attempts, audit, addresses))
                .permitAll())
            // Step 14: every refusal of a logged-in user (403) is written to the audit log.
            .exceptionHandling(denied -> denied.accessDeniedHandler(new AuditingAccessDeniedHandler(audit)))
            // Logout (security review C3): a POST with a CSRF token (Spring's default) that ends
            // the session on the server, forgets the login and tells the browser to delete the
            // cookie. Spring also gives a NEW session id at every login (session fixation
            // protection, on by default), so an id planted before login is useless afterwards.
            .logout(logout -> logout
                .logoutSuccessUrl("/login?logout")
                .invalidateHttpSession(true)
                .clearAuthentication(true)
                .deleteCookies("JSESSIONID"));
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
