package com.torquebook;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Role;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Local demo data only: a fictional business and four fake users with obviously fake
 * passwords (stored hashed). Runs once at startup if the database is empty.
 */
@Component
public class DemoDataSeeder implements ApplicationRunner {

    private final BusinessRepository businesses;
    private final AppUserRepository users;
    private final PasswordEncoder encoder;

    public DemoDataSeeder(BusinessRepository businesses, AppUserRepository users,
                          PasswordEncoder encoder) {
        this.businesses = businesses;
        this.users = users;
        this.encoder = encoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (businesses.count() > 0) return;
        Business shop = businesses.save(new Business("Demo Auto & Maintenance Shop"));
        add(shop, "demo.admin", "demo-only-admin-pw", "Alex Admin", Role.ADMINISTRATOR);
        add(shop, "demo.manager", "demo-only-manager-pw", "Morgan Manager", Role.DEPARTMENT_MANAGER);
        add(shop, "demo.supervisor", "demo-only-supervisor-pw", "Sam Supervisor", Role.WORK_CENTER_SUPERVISOR);
        add(shop, "demo.tech", "demo-only-tech-pw", "Taylor Technician", Role.TECHNICIAN);
    }

    private void add(Business b, String username, String rawPassword, String name, Role role) {
        users.save(new AppUser(b, username, encoder.encode(rawPassword), name, role));
    }
}
