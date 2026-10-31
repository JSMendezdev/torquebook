package com.torquebook;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Department;
import com.torquebook.domain.Role;
import com.torquebook.domain.WorkCenter;
import com.torquebook.org.OrgService;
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
    private final OrgService org;

    public DemoDataSeeder(BusinessRepository businesses, AppUserRepository users,
                          PasswordEncoder encoder, OrgService org) {
        this.businesses = businesses;
        this.users = users;
        this.encoder = encoder;
        this.org = org;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (businesses.count() > 0) return;
        Business shop = businesses.save(new Business("Demo Auto & Maintenance Shop"));
        Department shopFloor = org.createDepartment(shop, "Shop Floor");
        Department facilities = org.createDepartment(shop, "Facilities");
        WorkCenter bayA = org.createWorkCenter(shop, shopFloor, "Bay A");
        org.createWorkCenter(shop, shopFloor, "Bay B");
        org.createWorkCenter(shop, facilities, "Building Systems");
        // The Administrator is org-wide, so has no department or work center.
        add(shop, "demo.admin", "demo-only-admin-pw", "Alex Admin", Role.ADMINISTRATOR, null, null);
        add(shop, "demo.manager", "demo-only-manager-pw", "Morgan Manager", Role.DEPARTMENT_MANAGER, shopFloor, null);
        add(shop, "demo.supervisor", "demo-only-supervisor-pw", "Sam Supervisor", Role.WORK_CENTER_SUPERVISOR, shopFloor, bayA);
        add(shop, "demo.tech", "demo-only-tech-pw", "Taylor Technician", Role.TECHNICIAN, shopFloor, bayA);
    }

    private void add(Business b, String username, String rawPassword, String name, Role role,
                     Department department, WorkCenter workCenter) {
        users.save(new AppUser(b, username, encoder.encode(rawPassword), name, role,
                department, workCenter));
    }
}
