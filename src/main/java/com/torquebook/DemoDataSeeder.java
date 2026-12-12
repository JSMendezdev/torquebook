package com.torquebook;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Department;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.Role;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.WorkCenter;
import com.torquebook.equipment.EquipmentInput;
import com.torquebook.equipment.EquipmentService;
import com.torquebook.org.OrgService;
import com.torquebook.tasks.MaintenanceTaskService;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.tasks.CompletionService;
import com.torquebook.tasks.SampleTaskCards;
import com.torquebook.tasks.TaskCardInput;
import com.torquebook.tasks.TaskCardService;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Local demo data only: a fictional business, org, four machines and six fake users with obviously fake
 * passwords (stored hashed). Runs once at startup if the database is empty.
 *
 * The setting torquebook.demo.scenario picks which fictional business is shown: "auto-shop"
 * (the default, built in run() below), or "collision" or "telecom" (data in DemoScenarios).
 *
 * ONLY with the "dev" profile (security review B1): the passwords are published in the README,
 * so these accounts must never exist on a real server. ./mvnw spring-boot:run and the tests turn
 * the profile on (see pom.xml); anything else starts with no demo data. Removing this class
 * before a real deployment is still a recorded deployment blocker.
 */
@Profile("dev")
@Component
public class DemoDataSeeder implements ApplicationRunner {

    private final BusinessRepository businesses;
    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final OrgService org;
    private final EquipmentService equipment;
    private final TaskCardService taskCards;
    private final MaintenanceTaskService tasks;
    private final CompletionService completion;
    private final String scenarioKey;

    public DemoDataSeeder(BusinessRepository businesses, AppUserRepository users,
                          PasswordEncoder encoder, OrgService org,
                          EquipmentService equipment, TaskCardService taskCards,
                          MaintenanceTaskService tasks, CompletionService completion,
                          @Value("${torquebook.demo.scenario:auto-shop}") String scenarioKey) {
        this.completion = completion;
        this.scenarioKey = scenarioKey.strip().toLowerCase(Locale.ROOT);
        // A mistyped scenario stops the start with a clear message instead of quietly showing
        // the default one.
        if (!DemoScenarios.keys().contains(this.scenarioKey)) {
            throw new IllegalStateException("Unknown torquebook.demo.scenario '" + scenarioKey
                    + "'. Choose one of: " + String.join(", ", DemoScenarios.keys()) + ".");
        }
        this.businesses = businesses;
        this.users = users;
        this.encoder = encoder;
        this.org = org;
        this.equipment = equipment;
        this.taskCards = taskCards;
        this.tasks = tasks;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (businesses.count() > 0) return;
        DemoScenarios.Scenario other = DemoScenarios.find(scenarioKey);
        if (other != null) {
            seed(other);
            return;
        }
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
        Equipment compressor = machine(admin, bayA, "Shop Air Compressor", "EQ-001", "AC-200", "DEMO-SN-0001");
        Equipment generator = machine(admin, building, "Backup Generator", "EQ-002", "BG-50", "DEMO-SN-0002");
        Equipment fan = machine(admin, building, "Ventilation Fan", "EQ-003", "VF-12", "DEMO-SN-0003");
        Equipment pump = machine(admin, bayB, "Hydraulic Pump", "EQ-004", "HP-7", "DEMO-SN-0004");
        // The four fixed sample task cards, created as the Administrator, in order TC-001..TC-004.
        List<TaskCard> cards = SampleTaskCards.all().stream().map(card -> taskCards.create(admin, card)).toList();
        // Sample tasks. Due dates are RELATIVE TO TODAY, so whenever the demo is started there
        // is always overdue work and upcoming work to show.
        LocalDate today = tasks.today();
        task(admin, pump, cards.get(3), today.minusDays(3));         // overdue
        task(admin, fan, cards.get(2), today.minusDays(10));         // overdue
        task(admin, compressor, cards.get(0), today.plusDays(5));    // upcoming
        task(admin, generator, cards.get(1), today.plusDays(30));    // upcoming
        add(shop, "demo.manager", "demo-only-manager-pw", "Morgan Manager", Role.DEPARTMENT_MANAGER, shopFloor, null);
        add(shop, "demo.supervisor", "demo-only-supervisor-pw", "Sam Supervisor", Role.WORK_CENTER_SUPERVISOR, shopFloor, bayA);
        add(shop, "demo.tech", "demo-only-tech-pw", "Taylor Technician", Role.TECHNICIAN, shopFloor, bayA);
        // One Technician in each of the other two work centers, so every seeded task has
        // somebody it can be assigned to (a task goes to a member of its machine's work center).
        add(shop, "demo.tech.bayb", "demo-only-tech-bayb-pw", "Riley Technician", Role.TECHNICIAN, shopFloor, bayB);
        add(shop, "demo.tech.facilities", "demo-only-tech-facilities-pw", "Casey Technician", Role.TECHNICIAN,
                facilities, building);
    }

    /**
     * Builds one of the extra scenarios from its data. The same six usernames and passwords as
     * the default demo, placed in this scenario's departments and work centers.
     */
    private void seed(DemoScenarios.Scenario s) {
        Business business = businesses.save(new Business(s.businessName()));
        Map<String, Department> departments = new HashMap<>();
        Map<String, WorkCenter> workCenters = new HashMap<>();
        for (DemoScenarios.Dept d : s.departments()) {
            Department department = org.createDepartment(business, d.name());
            departments.put(d.name(), department);
            for (String name : d.workCenters()) {
                workCenters.put(name, org.createWorkCenter(business, department, name));
            }
        }
        AppUser admin = add(business, "demo.admin", "demo-only-admin-pw", "Alex Admin", Role.ADMINISTRATOR, null, null);
        Map<String, Equipment> machines = new HashMap<>();
        for (DemoScenarios.Machine m : s.machines()) {
            machines.put(m.code(), machine(admin, workCenters.get(m.workCenter()), m.name(), m.code(), m.model(), m.serial()));
        }
        Map<String, TaskCard> cards = new HashMap<>();
        for (TaskCardInput card : s.cards()) {
            cards.put(card.cardCode(), taskCards.create(admin, card));
        }
        LocalDate today = tasks.today();
        for (DemoScenarios.Due due : s.tasks()) {
            task(admin, machines.get(due.machineCode()), cards.get(due.cardCode()), today.plusDays(due.daysFromToday()));
        }
        DemoScenarios.Staff staff = s.staff();
        WorkCenter first = workCenters.get(staff.supervisorWorkCenter());
        WorkCenter second = workCenters.get(staff.techTwoWorkCenter());
        WorkCenter third = workCenters.get(staff.techThreeWorkCenter());
        add(business, "demo.manager", "demo-only-manager-pw", "Morgan Manager", Role.DEPARTMENT_MANAGER,
                departments.get(staff.managerDepartment()), null);
        add(business, "demo.supervisor", "demo-only-supervisor-pw", "Sam Supervisor", Role.WORK_CENTER_SUPERVISOR,
                first.getDepartment(), first);
        // The Technician of each work center, remembered by the work center's id for the step below.
        Map<Long, AppUser> technicians = new HashMap<>();
        technicians.put(first.getId(), add(business, "demo.tech", "demo-only-tech-pw", "Taylor Technician",
                Role.TECHNICIAN, first.getDepartment(), first));
        technicians.put(second.getId(), add(business, "demo.tech.bayb", "demo-only-tech-bayb-pw", "Riley Technician",
                Role.TECHNICIAN, second.getDepartment(), second));
        technicians.put(third.getId(), add(business, "demo.tech.facilities", "demo-only-tech-facilities-pw",
                "Casey Technician", Role.TECHNICIAN, third.getDepartment(), third));
        // Work that is already signed off, so the History page and the audit log have content.
        // It goes through the real steps: scheduled, assigned to a Technician of that work
        // center, then completed by that Technician (which also schedules the next one).
        for (DemoScenarios.Done done : s.completed()) {
            Equipment machine = machines.get(done.machineCode());
            MaintenanceTask task = tasks.schedule(admin, machine.getId(), cards.get(done.cardCode()).getId(),
                    today.plusDays(done.dueDaysFromToday()).toString());
            AppUser technician = technicians.get(machine.getWorkCenter().getId());
            tasks.assign(admin, task.getId(), technician.getId());
            completion.complete(technician, task.getId(), done.notes());
        }
    }

    private void task(AppUser admin, Equipment machine, TaskCard card, LocalDate due) {
        tasks.schedule(admin, machine.getId(), card.getId(), due.toString());
    }

    private Equipment machine(AppUser admin, WorkCenter workCenter, String name, String code,
                              String model, String serial) {
        return equipment.register(admin, workCenter.getId(),
                new EquipmentInput(name, code, "Fictional Demo Manufacturing", model, serial));
    }

    private AppUser add(Business b, String username, String rawPassword, String name, Role role,
                     Department department, WorkCenter workCenter) {
        return users.save(new AppUser(b, username, encoder.encode(rawPassword), name, role,
                department, workCenter));
    }
}
