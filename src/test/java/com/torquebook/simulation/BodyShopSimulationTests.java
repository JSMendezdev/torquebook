package com.torquebook.simulation;

import static org.assertj.core.api.Assertions.assertThat;

import com.torquebook.accounts.UserAccountService;
import com.torquebook.accounts.UserInput;
import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Department;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.Frequency;
import com.torquebook.domain.MaintenanceRecord;
import com.torquebook.domain.Role;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.TaskStatus;
import com.torquebook.domain.WorkCenter;
import com.torquebook.equipment.EquipmentHasOpenTasksException;
import com.torquebook.equipment.EquipmentInput;
import com.torquebook.equipment.EquipmentService;
import com.torquebook.equipment.StatusFilter;
import com.torquebook.history.HistoryService;
import com.torquebook.org.OrgService;
import com.torquebook.tasks.CompletionService;
import com.torquebook.tasks.MaintenanceTaskService;
import com.torquebook.tasks.TaskCardInput;
import com.torquebook.tasks.TaskCardService;
import jakarta.persistence.EntityManager;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Plays 26 weeks in the life of a FICTIONAL collision repair shop through the real services,
 * one working day at a time, and then checks that the data still makes sense.
 *
 * Why it exists: nobody who runs a body shop has used TorqueBook yet. The next best thing is
 * to invent a believable shop (35 machines, 20 task cards, a dozen people) and let it "use"
 * the program for half a year: people assign and sign off work, fall behind in a busy fortnight,
 * someone leaves, someone is hired, a machine moves, one is retired, a procedure is revised.
 *
 * How time passes: the application never asks the computer for the time directly. It asks one
 * Clock object (see TimeConfig). This test swaps that object for one whose hands it can move,
 * like passing a fake time source into a C++ class through its constructor.
 *
 * Every change goes through the same service methods a logged-in person's request reaches, as
 * that person, so permissions and scope are enforced exactly as on the pages.
 *
 * Normally the database is in memory. Run ./run-simulation.sh to write it to a file and open
 * the simulated shop in the browser. All names, machines and procedures are invented.
 */
@SpringBootTest
class BodyShopSimulationTests {

    static final int WEEKS = 26;
    static final String SHOP = "Simulated Collision and Paint Shop";
    /** LOCAL DEMO ONLY, like the demo users in the README: obviously fake, stored hashed. */
    static final String OWNER_PASSWORD = "sim-only-owner-pw";
    static final String FIRST_LOGIN_PASSWORD = "sim-only-first-login-pw";

    /** A clock the test can set. The application sees it as its one Clock. */
    static final class SimClock extends Clock {
        private volatile Instant now = Instant.now();
        private final ZoneId zone = ZoneId.systemDefault();
        void set(LocalDate day, LocalTime time) { now = day.atTime(time).atZone(zone).toInstant(); }
        @Override public ZoneId getZone() { return zone; }
        @Override public Clock withZone(ZoneId z) { return this; }
        @Override public Instant instant() { return now; }
    }

    @TestConfiguration
    static class ClockConfig {
        /** @Primary: where the application asks for "the Clock", it gets this one. */
        @Bean @Primary SimClock simClock() { return new SimClock(); }
    }

    /** In memory by default; in a file when -Dsim.dir=folder is given (see run-simulation.sh). */
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws IOException {
        String dir = System.getProperty("sim.dir");
        String url = "jdbc:h2:mem:bodyshopsim;DB_CLOSE_DELAY=-1";
        if (dir != null && !dir.isBlank()) {
            Path folder = Path.of(dir).toAbsolutePath();
            Files.createDirectories(folder);
            try (Stream<Path> old = Files.list(folder)) {
                for (Path p : old.filter(p -> p.getFileName().toString().startsWith("shop.")).toList()) Files.delete(p);
            }
            url = "jdbc:h2:file:" + folder.resolve("shop");
        }
        String finalUrl = url;
        registry.add("spring.datasource.url", () -> finalUrl);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
    }

    @Autowired SimClock clock;
    @Autowired BusinessRepository businesses;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired OrgService org;
    @Autowired EquipmentService equipment;
    @Autowired TaskCardService cards;
    @Autowired MaintenanceTaskService tasks;
    @Autowired CompletionService completion;
    @Autowired UserAccountService accounts;
    @Autowired HistoryService history;
    @Autowired EntityManager em;

    // ---- the shop, as the simulation remembers it ----
    final Random random = new Random(20261219);          // fixed seed: every run plays the same half year
    Business shop;
    AppUser owner;
    final Map<String, Department> departments = new LinkedHashMap<>();
    final Map<String, WorkCenter> workCenters = new LinkedHashMap<>();
    final Map<String, Equipment> machines = new LinkedHashMap<>();
    final Map<String, TaskCard> taskCards = new LinkedHashMap<>();
    final Map<Long, AppUser> people = new HashMap<>();                    // by user id, current version
    final Map<Long, List<Long>> techniciansOf = new HashMap<>();          // work center id -> user ids
    final Map<Long, Long> supervisorOf = new HashMap<>();                 // work center id -> user id
    final Map<Long, Long> managerOf = new HashMap<>();                    // department id -> user id
    final Set<Long> outOfService = new HashSet<>();                       // equipment ids
    final Map<Long, Integer> nextTechnician = new HashMap<>();            // round-robin position
    final Map<Long, Integer> completedBy = new HashMap<>();               // user id -> records signed

    // ---- what happened ----
    final List<String> unexpected = new ArrayList<>();   // any refusal the simulation did not plan: must stay empty
    final List<String> events = new ArrayList<>();       // the diary of planned events, for the report
    int onTime, late, worstLateDays, doneByOwnerBecauseNobodyWorksThere, assignments, refusedAsPlanned;

    @Test
    void halfAYearInABodyShopLeavesConsistentData() throws IOException {
        LocalDate end = LocalDate.now();                 // the simulation ends today, so the pages look current
        LocalDate start = end.minusWeeks(WEEKS).with(DayOfWeek.MONDAY);
        clock.set(start, LocalTime.of(7, 0));
        openTheShop(start);

        int workday = 0;
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            if (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY) continue;
            int week = (int) ((day.toEpochDay() - start.toEpochDay()) / 7) + 1;
            clock.set(day, LocalTime.of(7, 30));
            plannedEvents(week, day);
            assignTheWeekAhead(day);
            doTheWork(week, day);
            workday++;
        }
        clock.set(end, LocalTime.of(16, 45));

        String report = report(start, end, workday);
        System.out.println(report);
        Files.createDirectories(Path.of("target/simulation"));
        Files.writeString(Path.of("target/simulation/report.txt"), report);

        checkTheData(start);
    }

    // =====================================================================================
    // Day 0: the owner sets the shop up
    // =====================================================================================

    private void openTheShop(LocalDate start) {
        shop = businesses.save(new Business(SHOP));
        // The first Administrator cannot be created by "another Administrator", so this one row is
        // written directly, as FirstAdminSetup does on a real installation.
        owner = users.save(new AppUser(shop, "sim.owner", encoder.encode(OWNER_PASSWORD), "Dana Owner",
                Role.ADMINISTRATOR, null, null));
        people.put(owner.getId(), owner);

        department("Body and Frame", "Frame Bay", "Body Repair Bay", "Welding Station");
        department("Refinish", "Prep Area", "Paint Booth", "Mixing Room");
        department("Mechanical and Reassembly", "Mechanical Bay", "Alignment and Calibration Bay");
        department("Facilities", "Building Systems", "Detail and Wash Bay");

        // Twelve people. A small shop does not have one person per bay: Mixing Room, Alignment
        // and Calibration Bay and Building Systems have nobody of their own. On purpose.
        hire("sim.body.manager", "Lee Body Manager", Role.DEPARTMENT_MANAGER, "Body and Frame", null);
        hire("sim.paint.manager", "Pat Paint Manager", Role.DEPARTMENT_MANAGER, "Refinish", null);
        hire("sim.frame.lead", "Jo Frame Lead", Role.WORK_CENTER_SUPERVISOR, "Body and Frame", "Frame Bay");
        hire("sim.paint.lead", "Kim Paint Lead", Role.WORK_CENTER_SUPERVISOR, "Refinish", "Paint Booth");
        hire("sim.tech.frame", "Avery Frame Tech", Role.TECHNICIAN, "Body and Frame", "Frame Bay");
        hire("sim.tech.body1", "Blake Body Tech", Role.TECHNICIAN, "Body and Frame", "Body Repair Bay");
        hire("sim.tech.body2", "Cameron Body Tech", Role.TECHNICIAN, "Body and Frame", "Body Repair Bay");
        hire("sim.tech.weld", "Drew Welder", Role.TECHNICIAN, "Body and Frame", "Welding Station");
        hire("sim.tech.prep", "Emery Prepper", Role.TECHNICIAN, "Refinish", "Prep Area");
        hire("sim.tech.paint", "Finley Painter", Role.TECHNICIAN, "Refinish", "Paint Booth");
        hire("sim.tech.mech", "Gray Mechanic", Role.TECHNICIAN, "Mechanical and Reassembly", "Mechanical Bay");
        hire("sim.tech.detail", "Harper Detailer", Role.TECHNICIAN, "Facilities", "Detail and Wash Bay");

        machine("Frame Bay", "BS-001", "Frame Straightening Bench", "FB-3000");
        machine("Frame Bay", "BS-002", "Electronic Measuring System", "MS-20");
        machine("Frame Bay", "BS-003", "10-Ton Pulling Tower", "PT-10");
        // Two identical lifts with the SAME NAME: allowed, only the code must be unique.
        machine("Body Repair Bay", "BS-004", "Two-Post Vehicle Lift", "VL-10");
        machine("Body Repair Bay", "BS-005", "Two-Post Vehicle Lift", "VL-10");
        machine("Body Repair Bay", "BS-006", "Dent Pulling Station", "DP-4");
        machine("Body Repair Bay", "BS-007", "Dust Extraction Unit", "DX-2");
        machine("Welding Station", "BS-008", "Resistance Spot Welder", "SW-9");
        machine("Welding Station", "BS-009", "MIG Welder (Steel)", "MW-250");
        machine("Welding Station", "BS-010", "MIG Welder (Aluminum)", "MW-250A");
        machine("Welding Station", "BS-011", "Old MIG Welder", "MW-180");
        machine("Prep Area", "BS-012", "Downdraft Prep Station", "PS-12");
        machine("Prep Area", "BS-013", "Infrared Curing Lamp", "IR-6");
        machine("Prep Area", "BS-014", "Sanding Vacuum System", "SV-3");
        machine("Paint Booth", "BS-015", "Downdraft Paint Booth 1", "PB-27");
        machine("Paint Booth", "BS-016", "Downdraft Paint Booth 2", "PB-27");
        machine("Paint Booth", "BS-017", "Breathing Air Filtration Unit", "BA-4");
        machine("Mixing Room", "BS-018", "Paint Mixing Scale", "PS-5");
        machine("Mixing Room", "BS-019", "Paint Mixing Bank", "MB-64");
        machine("Mixing Room", "BS-020", "Spray Gun Washer", "GW-2");
        machine("Mixing Room", "BS-021", "Solvent Recycler", "SR-5");
        machine("Mechanical Bay", "BS-022", "Scissor Lift", "SL-9");
        machine("Mechanical Bay", "BS-023", "A/C Recovery Machine", "AC-134");
        machine("Mechanical Bay", "BS-024", "Tire Changer", "TC-22");
        machine("Mechanical Bay", "BS-025", "Wheel Balancer", "WB-7");
        machine("Alignment and Calibration Bay", "BS-026", "Wheel Alignment Rack", "AR-4");
        machine("Alignment and Calibration Bay", "BS-027", "Driver-Assist Calibration Target Frame", "CT-1");
        machine("Alignment and Calibration Bay", "BS-028", "Diagnostic Scan Tool", "DS-8");
        machine("Building Systems", "BS-029", "Rotary Screw Air Compressor", "RC-25");
        machine("Building Systems", "BS-030", "Refrigerated Air Dryer", "RD-25");
        machine("Building Systems", "BS-031", "Emergency Eyewash Station", "EW-1");
        machine("Building Systems", "BS-032", "Fire Extinguisher Set", "FE-12");
        machine("Detail and Wash Bay", "BS-033", "Pressure Washer", "PW-3");
        machine("Detail and Wash Bay", "BS-034", "Wet/Dry Shop Vacuum", "VC-16");

        // Twenty invented procedures. Each is then scheduled once per machine it applies to;
        // after that the program schedules the next one itself at every sign-off.
        int n = 0;
        n = plan(start, n, "BC-01", "Paint Booth - Weekly Filter and Pressure Check", Frequency.WEEKLY, 15,
                List.of("Read the booth pressure gauge and write it in the notes.", "Look at the intake and exhaust filters.",
                        "Replace any filter that is loaded.", "Sweep the floor grates."), "BS-015", "BS-016", "BS-012");
        n = plan(start, n, "BC-02", "Paint Booth - Quarterly Burner and Airflow Service", Frequency.QUARTERLY, 120,
                List.of("Lock out the booth.", "Inspect the burner and the fan belts.", "Replace all filters.",
                        "Measure airflow at three points and note the readings."), "BS-015", "BS-016");
        n = plan(start, n, "BC-03", "Vehicle Lift - Monthly Safety Inspection", Frequency.MONTHLY, 30,
                List.of("Check the arms, pads and locks.", "Check cables or hoses for wear and leaks.",
                        "Raise and lower once with no load; listen for unusual noise.", "Check the anchor bolts."),
                "BS-004", "BS-005", "BS-022");
        n = plan(start, n, "BC-04", "Vehicle Lift - Yearly Inspection", Frequency.ANNUAL, 90,
                List.of("Take the lift out of use.", "Inspect every structural part, cable, pulley and lock.",
                        "Test under load.", "Attach the inspection label and note its date."), "BS-004", "BS-005", "BS-022");
        n = plan(start, n, "BC-05", "Frame Equipment - Quarterly Chain, Clamp and Anchor Inspection", Frequency.QUARTERLY, 60,
                List.of("Inspect every chain link for stretch or cracks.", "Inspect clamps and anchor pots.",
                        "Check hydraulic hoses and couplers.", "Remove damaged chains from service."), "BS-001", "BS-003");
        n = plan(start, n, "BC-06", "Measuring System - Monthly Calibration Check", Frequency.MONTHLY, 45,
                List.of("Run the built-in self check.", "Measure the reference fixture.", "Compare with the reference values.",
                        "Save the report."), "BS-002");
        n = plan(start, n, "BC-07", "Welder - Monthly Tips, Cables and Test Welds", Frequency.MONTHLY, 40,
                List.of("Inspect cables, clamps and the gun.", "Dress or replace tips.", "Make two test welds on scrap of the same gauge.",
                        "Pull the test welds apart and note the result."), "BS-008", "BS-009", "BS-010", "BS-011");
        n = plan(start, n, "BC-08", "Air Compressor - Weekly Drain and Check", Frequency.WEEKLY, 10,
                List.of("Drain the moisture trap.", "Check the oil level.", "Note the running hours."), "BS-029");
        n = plan(start, n, "BC-09", "Compressed Air - Quarterly Service", Frequency.QUARTERLY, 90,
                List.of("Lock out and release pressure.", "Change the filters.", "Check belts and fittings for leaks.",
                        "Restore power and run for five minutes."), "BS-029", "BS-030");
        n = plan(start, n, "BC-10", "Breathing Air - Monthly Filter and Monitor Check", Frequency.MONTHLY, 20,
                List.of("Check the filter indicators.", "Test the monitor alarm.", "Inspect the hoses and couplers."), "BS-017");
        n = plan(start, n, "BC-11", "Mixing Scale - Monthly Accuracy Check", Frequency.MONTHLY, 15,
                List.of("Clean the pan.", "Weigh the reference weights.", "Note the readings."), "BS-018");
        n = plan(start, n, "BC-12", "Gun Washer - Weekly Clean and Solvent Check", Frequency.WEEKLY, 15,
                List.of("Check the solvent level and condition.", "Clean the nozzles and the filter.", "Check the lid seal."), "BS-020");
        n = plan(start, n, "BC-13", "Solvent Recycler - Monthly Clean-Out", Frequency.MONTHLY, 30,
                List.of("Let the unit cool.", "Remove the residue bag.", "Inspect the gasket.", "Note the amount recovered."), "BS-021");
        n = plan(start, n, "BC-14", "Dust and Vacuum Systems - Monthly Filter Service", Frequency.MONTHLY, 25,
                List.of("Empty the collector.", "Clean or replace the filter.", "Check the hoses for splits."),
                "BS-007", "BS-014", "BS-034");
        n = plan(start, n, "BC-15", "A/C Recovery Machine - Quarterly Filter and Scale Check", Frequency.QUARTERLY, 30,
                List.of("Check the filter life counter.", "Check the scale with the reference weight.", "Inspect the hoses and seals."),
                "BS-023");
        n = plan(start, n, "BC-16", "Alignment Rack - Calibration Every 6 Months", Frequency.SEMIANNUAL, 120,
                List.of("Level check of the rack.", "Run the sensor calibration routine.", "Save the calibration report."), "BS-026");
        n = plan(start, n, "BC-17", "Calibration Targets - Quarterly Condition and Level Check", Frequency.QUARTERLY, 30,
                List.of("Inspect the targets for damage or fading.", "Check the frame is square and level.", "Check the floor marks."),
                "BS-027");
        n = plan(start, n, "BC-18", "Safety Equipment - Monthly Check", Frequency.MONTHLY, 10,
                List.of("Check it is in place and not blocked.", "Check the seal, gauge or flow.", "Initial the tag."),
                "BS-031", "BS-032");
        n = plan(start, n, "BC-19", "Tire Equipment - Quarterly Service", Frequency.QUARTERLY, 45,
                List.of("Lubricate as marked.", "Check the air lines.", "Run the self calibration and note the result."),
                "BS-024", "BS-025");
        plan(start, n, "BC-20", "Pressure Washer - Monthly Hose and Pump Check", Frequency.MONTHLY, 15,
                List.of("Inspect the hose and the wand.", "Check the pump oil.", "Clean the inlet filter."), "BS-033");
        // BS-006, BS-013, BS-019 and BS-028 have no procedure at all. Real shops have such machines.
    }

    private void department(String name, String... workCenterNames) {
        Department d = org.createDepartment(owner, name);
        departments.put(name, d);
        for (String w : workCenterNames) workCenters.put(w, org.createWorkCenter(owner, d.getId(), w));
    }

    private AppUser hire(String username, String name, Role role, String department, String workCenter) {
        Long wc = workCenter == null ? null : workCenters.get(workCenter).getId();
        AppUser u = accounts.create(owner, new UserInput(username, name, role.name(),
                departments.get(department).getId(), wc), FIRST_LOGIN_PASSWORD);
        remember(u);
        return u;
    }

    /** Files a person under their current role and work center, removing any earlier filing. */
    private void remember(AppUser u) {
        people.put(u.getId(), u);
        techniciansOf.values().forEach(list -> list.remove(u.getId()));
        supervisorOf.values().remove(u.getId());
        managerOf.values().remove(u.getId());
        if (!u.isEnabled()) return;
        if (u.getRole() == Role.TECHNICIAN) {
            techniciansOf.computeIfAbsent(u.getWorkCenter().getId(), k -> new ArrayList<>()).add(u.getId());
        } else if (u.getRole() == Role.WORK_CENTER_SUPERVISOR) {
            supervisorOf.put(u.getWorkCenter().getId(), u.getId());
        } else if (u.getRole() == Role.DEPARTMENT_MANAGER) {
            managerOf.put(u.getDepartment().getId(), u.getId());
        }
    }

    private Equipment machine(String workCenter, String code, String name, String model) {
        Equipment e = equipment.register(owner, workCenters.get(workCenter).getId(),
                new EquipmentInput(name, code, "Fictional Demo Manufacturing", model, "SIM-SN-" + code.substring(3)));
        machines.put(code, e);
        return e;
    }

    /** Creates a card and schedules its first task on each machine, spread over the first weeks. */
    private int plan(LocalDate start, int n, String code, String title, Frequency frequency, int minutes,
                     List<String> steps, String... machineCodes) {
        TaskCard card = cards.create(owner, new TaskCardInput(code, title, null, frequency, minutes,
                null, null, "Follow the shop's lockout and protective equipment rules.", steps));
        taskCards.put(code, card);
        int spread = frequency == Frequency.WEEKLY ? 5 : 20;
        for (String m : machineCodes) {
            tasks.schedule(owner, machines.get(m).getId(), card.getId(), start.plusDays(1 + (n++ * 3) % spread).toString());
        }
        return n;
    }

    // =====================================================================================
    // Things that happen to a shop during half a year
    // =====================================================================================

    private void plannedEvents(int week, LocalDate day) {
        boolean monday = day.getDayOfWeek() == DayOfWeek.MONDAY;
        if (week == 3 && monday) {
            Equipment e = machine("Body Repair Bay", "BS-035", "Nitrogen Plastic Welder", "NW-2");
            tasks.schedule(owner, e.getId(), taskCards.get("BC-07").getId(), day.plusDays(10).toString());
            events.add(day + "  New machine BS-035 registered and put on the welder card.");
        }
        if (week == 5 && monday) {
            AppUser leaving = byUsername("sim.tech.body2");
            var change = accounts.disable(owner, leaving.getId());
            remember(change.user());
            events.add(day + "  Cameron Body Tech left. Account disabled; " + change.unassignedTasks()
                    + " open task(s) went back to 'not assigned' by themselves.");
        }
        if (week == 6 && monday) {
            hire("sim.tech.body3", "Indigo Body Tech", Role.TECHNICIAN, "Body and Frame", "Body Repair Bay");
            events.add(day + "  Indigo Body Tech hired into Body Repair Bay.");
        }
        if (week == 8 && monday) {
            TaskCard card = cards.requireFor(owner, taskCards.get("BC-01").getId());
            cards.revise(owner, card.getId(), new TaskCardInput("BC-01", card.getTitle(), null, Frequency.WEEKLY, 20, null, null,
                    "Follow the shop's lockout and protective equipment rules.",
                    List.of("Read the booth pressure gauge and write it in the notes.", "Look at the intake and exhaust filters.",
                            "Replace any filter that is loaded.", "Sweep the floor grates.",
                            "NEW: wipe the light covers and check that every light works.")));
            events.add(day + "  Procedure BC-01 revised (a fifth step). It is now revision 2.");
        }
        if (week == 11 && monday) moveTheSecondLift(day);
        if (week == 13 && monday) {
            var result = equipment.retire(owner, machines.get("BS-011").getId());
            events.add(day + "  Old MIG Welder BS-011 retired; " + result.cancelledTasks() + " open task(s) cancelled with it.");
        }
        if (week == 14 && monday) setStatus("BS-016", "OUT_OF_SERVICE", day, "Paint Booth 2 out of service (burner fault).");
        if (week == 16 && monday) setStatus("BS-016", "ACTIVE", day, "Paint Booth 2 back in service.");
        if (week == 17 && monday) {
            cards.retire(owner, taskCards.get("BC-13").getId());
            events.add(day + "  Procedure BC-13 retired (the solvent recycler is now serviced by a contractor).");
        }
        if (week == 19 && day.getDayOfWeek() == DayOfWeek.WEDNESDAY) closeForTheHoliday(day);
        if (week == 21 && monday) {
            AppUser prepper = byUsername("sim.tech.prep");
            var change = accounts.update(owner, prepper.getId(), new UserInput(prepper.getUsername(), prepper.getDisplayName(),
                    Role.TECHNICIAN.name(), departments.get("Refinish").getId(), workCenters.get("Paint Booth").getId()));
            remember(change.user());
            events.add(day + "  Emery Prepper moved from Prep Area to Paint Booth; " + change.unassignedTasks()
                    + " open task(s) unassigned. Prep Area now has nobody.");
        }
        if (week == 23 && monday) thingsPeopleMustNotBeAbleToDo(day);
    }

    /** A machine cannot change work center while it has open tasks. The owner has to work around it. */
    private void moveTheSecondLift(LocalDate day) {
        Equipment lift = machines.get("BS-005");
        Long target = workCenters.get("Mechanical Bay").getId();
        EquipmentInput same = new EquipmentInput("Two-Post Vehicle Lift", "BS-005", "Fictional Demo Manufacturing", "VL-10", "SIM-SN-005");
        try {
            equipment.update(owner, lift.getId(), target, same, null);
            unexpected.add("Moving BS-005 with open tasks should have been refused.");
        } catch (EquipmentHasOpenTasksException expected) {
            refusedAsPlanned++;
        }
        List<Object[]> open = em.createQuery("select t.id, t.taskCard.id, t.dueDate from MaintenanceTask t"
                + " where t.equipment.id = :e and t.status = :open", Object[].class)
                .setParameter("e", lift.getId()).setParameter("open", TaskStatus.OPEN).getResultList();
        for (Object[] t : open) tasks.cancel(owner, (Long) t[0]);
        machines.put("BS-005", equipment.update(owner, lift.getId(), target, same, null));
        for (Object[] t : open) {
            LocalDate due = (LocalDate) t[2];
            tasks.schedule(owner, lift.getId(), (Long) t[1], (due.isBefore(day) ? day : due).toString());
        }
        events.add(day + "  Lift BS-005 moved to Mechanical Bay. Refused at first because it had " + open.size()
                + " open task(s); they had to be cancelled, the lift moved, and the tasks scheduled again by hand.");
    }

    private void setStatus(String code, String status, LocalDate day, String what) {
        Equipment e = equipment.requireVisibleTo(owner, machines.get(code).getId());
        machines.put(code, equipment.update(owner, e.getId(), e.getWorkCenter().getId(), new EquipmentInput(e.getName(),
                e.getEquipmentCode(), e.getManufacturer(), e.getModel(), e.getSerialNumber()), status));
        if (status.equals("ACTIVE")) outOfService.remove(e.getId()); else outOfService.add(e.getId());
        events.add(day + "  " + what);
    }

    /** The shop is closed Thursday and Friday: whoever may schedule moves that work to Monday. */
    private void closeForTheHoliday(LocalDate wednesday) {
        LocalDate monday = wednesday.plusDays(5);
        List<Long> due = em.createQuery("select t.id from MaintenanceTask t where t.business.id = :b and t.status = :open"
                + " and t.dueDate > :wed and t.dueDate < :mon", Long.class)
                .setParameter("b", shop.getId()).setParameter("open", TaskStatus.OPEN)
                .setParameter("wed", wednesday).setParameter("mon", monday).getResultList();
        for (Long id : due) tasks.reschedule(owner, id, monday.toString());
        events.add(wednesday + "  Shop closed Thursday and Friday: " + due.size() + " task(s) moved to Monday, one at a time.");
    }

    /** Each of these must be refused. A refusal is counted; anything that goes through is a fault. */
    private void thingsPeopleMustNotBeAbleToDo(LocalDate day) {
        Long frameTask = anyOpenTaskIn("Frame Bay");
        Long paintTask = anyOpenTaskIn("Paint Booth");
        AppUser painter = byUsername("sim.tech.paint"), frameLead = byUsername("sim.frame.lead"),
                bodyManager = byUsername("sim.body.manager"), otherShopAdmin = users.findByUsername("demo.admin").orElseThrow();
        mustBeRefused("a Technician signing off a task that is not theirs", () -> completion.complete(painter, frameTask, "not mine"));
        mustBeRefused("a Department Manager signing off work", () -> completion.complete(bodyManager, frameTask, "manager"));
        mustBeRefused("a Supervisor assigning a task of another work center",
                () -> tasks.assign(frameLead, paintTask, painter.getId()));
        mustBeRefused("a Manager scheduling in another department",
                () -> tasks.schedule(bodyManager, machines.get("BS-015").getId(), taskCards.get("BC-01").getId(), day.plusDays(3).toString()));
        mustBeRefused("a Technician registering a machine", () -> equipment.register(painter,
                workCenters.get("Paint Booth").getId(), new EquipmentInput("Sneaky Machine", "BS-900", null, null, null)));
        mustBeRefused("a second machine with a code that exists (different capitals and spaces)", () -> equipment.register(owner,
                workCenters.get("Frame Bay").getId(), new EquipmentInput("Copy", "  bs-001 ", null, null, null)));
        mustBeRefused("the Administrator of ANOTHER business opening this shop's task",
                () -> tasks.requireVisibleTo(otherShopAdmin, frameTask));
        mustBeRefused("the Administrator of another business signing off this shop's task",
                () -> completion.complete(otherShopAdmin, frameTask, "wrong business"));
        mustBeRefused("a disabled person being given a task",
                () -> tasks.assign(owner, anyOpenTaskIn("Body Repair Bay"), byUsername("sim.tech.body2").getId()));
        events.add(day + "  Nine things that must not be possible were tried; see 'refused as planned' below.");
    }

    private void mustBeRefused(String what, Runnable attempt) {
        try {
            attempt.run();
            unexpected.add("NOT REFUSED: " + what);
        } catch (RuntimeException refused) {
            refusedAsPlanned++;
        }
    }

    private Long anyOpenTaskIn(String workCenter) {
        return em.createQuery("select t.id from MaintenanceTask t where t.equipment.workCenter.id = :w and t.status = :open"
                + " order by t.dueDate, t.id", Long.class).setParameter("w", workCenters.get(workCenter).getId())
                .setParameter("open", TaskStatus.OPEN).setMaxResults(1).getSingleResult();
    }

    private AppUser byUsername(String username) {
        return people.values().stream().filter(u -> u.getUsername().equals(username)).findFirst().orElseThrow();
    }

    // =====================================================================================
    // An ordinary working day
    // =====================================================================================

    /** Each morning the Supervisor (or, where there is none, the Manager or the owner) hands out the next 7 days. */
    private void assignTheWeekAhead(LocalDate day) {
        List<Object[]> waiting = em.createQuery("select t.id, t.equipment.workCenter.id, t.equipment.workCenter.department.id"
                + " from MaintenanceTask t where t.business.id = :b and t.status = :open and t.assignedTo is null"
                + " and t.dueDate <= :until order by t.dueDate, t.id", Object[].class)
                .setParameter("b", shop.getId()).setParameter("open", TaskStatus.OPEN)
                .setParameter("until", day.plusDays(7)).getResultList();
        for (Object[] row : waiting) {
            Long taskId = (Long) row[0], wc = (Long) row[1], dept = (Long) row[2];
            List<Long> technicians = techniciansOf.getOrDefault(wc, List.of());
            if (technicians.isEmpty()) continue;         // nobody works there: the owner does it (see doTheWork)
            int turn = nextTechnician.merge(wc, 1, Integer::sum);
            Long assignee = technicians.get(turn % technicians.size());
            Long assigner = supervisorOf.containsKey(wc) ? supervisorOf.get(wc) : managerOf.getOrDefault(dept, owner.getId());
            attempt("assign task " + taskId, () -> tasks.assign(people.get(assigner), taskId, assignee));
            assignments++;
        }
    }

    /** People sign off what is due. Mostly on the day, sometimes late, and hardly at all in a busy fortnight. */
    private void doTheWork(int week, LocalDate day) {
        boolean crunch = week == 9 || week == 10;        // two weeks of hail-damage work: maintenance slips
        boolean windingDown = week > WEEKS;              // the last days before the holidays: little gets done
        List<Object[]> due = em.createQuery("select t.id, a.id, t.dueDate, t.equipment.id, t.taskCard.codeKey"
                + " from MaintenanceTask t left join t.assignedTo a where t.business.id = :b and t.status = :open"
                + " and t.dueDate <= :today order by t.dueDate, t.id", Object[].class)
                .setParameter("b", shop.getId()).setParameter("open", TaskStatus.OPEN).setParameter("today", day).getResultList();
        int minute = 0;
        for (Object[] row : due) {
            Long taskId = (Long) row[0], assignee = (Long) row[1], machineId = (Long) row[3];
            LocalDate dueDate = (LocalDate) row[2];
            if (outOfService.contains(machineId)) continue;              // nobody services a machine that is down
            if (random.nextDouble() > (crunch ? 0.20 : windingDown ? 0.15 : 0.80)) continue;  // not today
            AppUser worker = assignee == null ? owner : people.get(assignee);
            minute += 7 + random.nextInt(25);
            clock.set(day, LocalTime.of(8, 0).plusMinutes(Math.min(minute, 520)));
            String notes = notes();
            boolean done = attempt("complete task " + taskId, () -> completion.complete(worker, taskId, notes));
            if (!done) continue;
            completedBy.merge(worker.getId(), 1, Integer::sum);
            if (assignee == null) doneByOwnerBecauseNobodyWorksThere++;
            int daysLate = (int) (day.toEpochDay() - dueDate.toEpochDay());
            if (daysLate > 0) { late++; worstLateDays = Math.max(worstLateDays, daysLate); } else onTime++;
        }
    }

    private String notes() {
        double r = random.nextDouble();
        if (r < 0.15) return "";
        if (r < 0.22) return "Found a worn part. Replacement ordered; still safe to use.";
        if (r < 0.28) return "Reading was slightly out. Adjusted and checked again: in range.";
        if (r < 0.60) return "Done. No faults found.";
        return "Completed as written.";
    }

    /** Runs something that SHOULD work. If the program refuses, that is written down and fails the test. */
    private boolean attempt(String what, Runnable action) {
        try {
            action.run();
            return true;
        } catch (RuntimeException e) {
            unexpected.add(clock.instant() + " " + what + ": " + e.getClass().getSimpleName() + " " + e.getMessage());
            return false;
        }
    }

    // =====================================================================================
    // Afterwards: does the data still make sense?
    // =====================================================================================

    private long count(String jpql, Object... keyValues) {
        var q = em.createQuery(jpql, Long.class);
        for (int i = 0; i < keyValues.length; i += 2) q.setParameter((String) keyValues[i], keyValues[i + 1]);
        return q.getSingleResult();
    }

    private void checkTheData(LocalDate start) {
        Long b = shop.getId();
        // 1. Nothing was refused that should have worked, and everything that should be refused was.
        assertThat(unexpected).as("refusals the simulation did not plan").isEmpty();
        assertThat(refusedAsPlanned).isEqualTo(10);

        // 2. One record per completed task, never two, never none.
        long completed = count("select count(t) from MaintenanceTask t where t.business.id = :b and t.status = :s",
                "b", b, "s", TaskStatus.COMPLETED);
        long records = count("select count(r) from MaintenanceRecord r where r.business.id = :b", "b", b);
        assertThat(records).isEqualTo(completed).isEqualTo(onTime + late);
        assertThat(completed).isGreaterThan(200);

        // 3. The chain never forks: no machine has two open tasks for the same card.
        long forks = em.createQuery("select count(*) from MaintenanceTask t where t.business.id = :b and t.status = :s"
                + " group by t.equipment.id, t.taskCard.id having count(*) > 1", Long.class)
                .setParameter("b", b).setParameter("s", TaskStatus.OPEN).getResultList().size();
        assertThat(forks).as("machine and card pairs with more than one open task").isZero();

        // 4. The chain never breaks: a machine in use, on a procedure in use, that was ever
        //    scheduled still has exactly one open task waiting.
        List<Object[]> pairs = em.createQuery("select t.equipment.id, t.taskCard.id,"
                + " sum(case when t.status = :open then 1 else 0 end) from MaintenanceTask t where t.business.id = :b"
                + " and t.equipment.status <> com.torquebook.domain.EquipmentStatus.RETIRED"
                + " and t.taskCard.status = com.torquebook.domain.TaskCardStatus.ACTIVE"
                + " group by t.equipment.id, t.taskCard.id", Object[].class)
                .setParameter("b", b).setParameter("open", TaskStatus.OPEN).getResultList();
        assertThat(pairs).hasSizeGreaterThan(30);
        assertThat(pairs).allSatisfy(p -> assertThat(((Number) p[2]).longValue()).as("open tasks for machine " + p[0] + ", card " + p[1]).isEqualTo(1));

        // 5. The retired welder has nothing open; the retired procedure created no new work
        //    after its open task was signed off.
        assertThat(count("select count(t) from MaintenanceTask t where t.equipment.id = :e and t.status = :s",
                "e", machines.get("BS-011").getId(), "s", TaskStatus.OPEN)).isZero();
        assertThat(count("select count(t) from MaintenanceTask t where t.taskCard.id = :c and t.status = :s",
                "c", taskCards.get("BC-13").getId(), "s", TaskStatus.OPEN)).isLessThanOrEqualTo(1);

        // 6. History keeps the past as it was: work on BC-01 done before the revision still
        //    says revision 1, work done after says revision 2.
        LocalDate revised = start.plusWeeks(7);
        Instant revisedAt = revised.atStartOfDay(clock.getZone()).toInstant();
        Long bc01 = taskCards.get("BC-01").getId();
        assertThat(count("select count(r) from MaintenanceRecord r where r.taskCard.id = :c and r.completedAt < :at and r.cardRevision <> 1",
                "c", bc01, "at", revisedAt)).isZero();
        assertThat(count("select count(r) from MaintenanceRecord r where r.taskCard.id = :c and r.completedAt < :at", "c", bc01, "at", revisedAt))
                .isGreaterThan(10);
        assertThat(count("select count(r) from MaintenanceRecord r where r.taskCard.id = :c and r.completedAt >= :at and r.cardRevision = 2",
                "c", bc01, "at", revisedAt)).isGreaterThan(20);
        // ... and a record stays with the work center where the work was done: the moved lift
        // has records in both bays.
        assertThat(count("select count(distinct r.workCenter.id) from MaintenanceRecord r where r.equipment.id = :e",
                "e", machines.get("BS-005").getId())).isEqualTo(2);

        // 7. The records really are spread over the half year, not stamped with today's date.
        Instant first = em.createQuery("select min(r.completedAt) from MaintenanceRecord r where r.business.id = :b", Instant.class)
                .setParameter("b", b).getSingleResult();
        assertThat(first).isBefore(start.plusWeeks(1).atStartOfDay(clock.getZone()).toInstant());

        // 8. Everyone sees what their role and place allow, through the same list the page uses.
        assertThat(history.listVisibleTo(owner, "", "", "", 0).getTotalElements()).isEqualTo(records);
        for (String username : List.of("sim.tech.frame", "sim.tech.paint", "sim.tech.mech", "sim.tech.body2")) {
            AppUser u = byUsername(username);
            assertThat(history.listVisibleTo(u, "", "", "", 0).getTotalElements()).as(username + " sees exactly their own work")
                    .isEqualTo(completedBy.getOrDefault(u.getId(), 0).longValue());
        }
        AppUser paintManager = byUsername("sim.paint.manager");
        long refinishRecords = count("select count(r) from MaintenanceRecord r where r.workCenter.department.id = :d",
                "d", departments.get("Refinish").getId());
        assertThat(history.listVisibleTo(paintManager, "", "", "", 0).getTotalElements()).isEqualTo(refinishRecords);
        assertThat(refinishRecords).isGreaterThan(50).isLessThan(records);
        for (MaintenanceRecord r : history.listVisibleTo(byUsername("sim.frame.lead"), "", "", "", 0).getContent()) {
            assertThat(r.getWorkCenter().getId()).isEqualTo(workCenters.get("Frame Bay").getId());
        }

        // 9. Two businesses in one database do not see each other (the demo shop is the other one).
        AppUser demoAdmin = users.findByUsername("demo.admin").orElseThrow();
        assertThat(history.listVisibleTo(demoAdmin, "BS-", "", "", 0).getTotalElements()).isZero();
        assertThat(equipment.listVisibleTo(demoAdmin, "BS-", StatusFilter.ALL, 0).getTotalElements()).isZero();
        assertThat(equipment.listVisibleTo(owner, "EQ-0", StatusFilter.ALL, 0).getTotalElements()).isZero();
        assertThat(equipment.listVisibleTo(owner, "", StatusFilter.ALL, 0).getTotalElements()).isEqualTo(35);

        // 10. The audit log has the whole half year.
        assertThat(count("select count(a) from AuditEvent a where a.business.id = :b", "b", b)).isGreaterThan(records * 2);
    }

    private String report(LocalDate start, LocalDate end, int workdays) {
        Long b = shop.getId();
        long open = count("select count(t) from MaintenanceTask t where t.business.id = :b and t.status = :s", "b", b, "s", TaskStatus.OPEN);
        long overdue = count("select count(t) from MaintenanceTask t where t.business.id = :b and t.status = :s and t.dueDate < :d",
                "b", b, "s", TaskStatus.OPEN, "d", end);
        long cancelled = count("select count(t) from MaintenanceTask t where t.business.id = :b and t.status = :s", "b", b, "s", TaskStatus.CANCELLED);
        long audit = count("select count(a) from AuditEvent a where a.business.id = :b", "b", b);
        StringBuilder s = new StringBuilder();
        s.append("BODY SHOP SIMULATION  ").append(start).append(" to ").append(end).append(" (").append(workdays).append(" working days)\n");
        s.append("Business: ").append(SHOP).append("\n");
        s.append("Departments ").append(departments.size()).append(", work centers ").append(workCenters.size())
                .append(", machines ").append(machines.size()).append(", task cards ").append(taskCards.size())
                .append(", people ").append(people.size()).append("\n");
        s.append("Assignments made: ").append(assignments).append("\n");
        s.append("Tasks signed off: ").append(onTime + late).append("  (on time ").append(onTime).append(", late ").append(late)
                .append(", worst ").append(worstLateDays).append(" days late)\n");
        s.append("Signed off by the owner because nobody belongs to that work center: ").append(doneByOwnerBecauseNobodyWorksThere).append("\n");
        s.append("Open today: ").append(open).append("  (overdue ").append(overdue).append(")   Cancelled: ").append(cancelled).append("\n");
        s.append("Audit log lines: ").append(audit).append("\n");
        s.append("Refused as planned: ").append(refusedAsPlanned).append("   Refused unexpectedly: ").append(unexpected.size()).append("\n");
        unexpected.forEach(u -> s.append("  UNEXPECTED ").append(u).append("\n"));
        s.append("Signed off per person:\n");
        completedBy.entrySet().stream().sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .forEach(e -> s.append("  ").append(String.format("%-22s %4d", people.get(e.getKey()).getDisplayName(), e.getValue())).append("\n"));
        s.append("Diary:\n");
        events.forEach(e -> s.append("  ").append(e).append("\n"));
        return s.toString();
    }
}
