package com.torquebook;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Department;
import com.torquebook.domain.Role;
import com.torquebook.domain.WorkCenter;
import com.torquebook.equipment.EquipmentInput;
import com.torquebook.equipment.EquipmentService;
import com.torquebook.org.OrgService;
import com.torquebook.tasks.SampleTaskCards;
import com.torquebook.tasks.TaskCardService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Local demo data only: a fictional business, org, four machines and four fake users with obviously fake
 * passwords (stored hashed). Runs once at startup if the database is empty.
 */
@Component
public class DemoDataSeeder implements ApplicationRunner {

    private final BusinessRepository businesses;
    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final OrgService org;
    private final EquipmentService equipment;
    private final TaskCardService taskCards;

    public DemoDataSeeder(BusinessRepository businesses, AppUserRepository users,
                          PasswordEncoder encoder, OrgService org,
                          EquipmentService equipment, TaskCardService taskCards) {
        this.businesses = businesses;
        this.users = users;
        this.encoder = encoder;
        this.org = org;
        this.equipment = equipment;
        this.taskCards = taskCards;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (businesses.count() > 0) return;
        Business shop = businesses.save(new Business("Demo Auto & Maintenance Shop"));
        Department shopFloor = org.createDepartment(shop, "Shop Floor");
        Department facilities = org.createDepartment(shop, "Facilities");
        WorkCenter bayA = org.createWorkCenter(shop, shopFloor, "Bay A");
        WorkCenter bayB = org.createWorkCenter(shop, shopFloor, "Bay B");
        WorkCenter building = org.createWorkCenter(shop, facilities, "Building Systems");
        // The Administrator is org-wide, so has no department or work center.
        AppUser admin = add(shop, "demo.admin", "demo-only-admin-pw", "Alex Admin", Role.ADMINISTRATOR, null, null);
        // Four fictional machines matching the sample task cards TC-001 to TC-004, registered
        // as the Administrator so they pass the same role and scope checks as a real request.
        machine(admin, bayA, "Shop Air Compressor", "EQ-001", "AC-200", "DEMO-SN-0001");
        machine(admin, building, "Backup Generator", "EQ-002", "BG-50", "DEMO-SN-0002");
        machine(admin, building, "Ventilation Fan", "EQ-003", "VF-12", "DEMO-SN-0003");
        machine(admin, bayB, "Hydraulic Pump", "EQ-004", "HP-7", "DEMO-SN-0004");
        // The four fixed sample task cards, created as the Administrator.
        SampleTaskCards.all().forEach(card -> taskCards.create(admin, card));
        add(shop, "demo.manager", "demo-only-manager-pw", "Morgan Manager", Role.DEPARTMENT_MANAGER, shopFloor, null);
        add(shop, "demo.supervisor", "demo-only-supervisor-pw", "Sam Supervisor", Role.WORK_CENTER_SUPERVISOR, shopFloor, bayA);
        add(shop, "demo.tech", "demo-only-tech-pw", "Taylor Technician", Role.TECHNICIAN, shopFloor, bayA);
    }

    private void machine(AppUser admin, WorkCenter workCenter, String name, String code,
                         String model, String serial) {
        equipment.register(admin, workCenter.getId(),
                new EquipmentInput(name, code, "Fictional Demo Manufacturing", model, serial));
    }

    private AppUser add(Business b, String username, String rawPassword, String name, Role role,
                     Department department, WorkCenter workCenter) {
        return users.save(new AppUser(b, username, encoder.encode(rawPassword), name, role,
                department, workCenter));
    }
}
