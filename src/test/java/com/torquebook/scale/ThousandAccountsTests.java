package com.torquebook.scale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AuditAction;
import com.torquebook.domain.AuditEvent;
import com.torquebook.domain.Business;
import com.torquebook.domain.Department;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.Frequency;
import com.torquebook.domain.MaintenanceRecord;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.Role;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.WorkCenter;
import jakarta.persistence.EntityManager;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.Session;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scale check: one business with 1,000 accounts and the data that goes with them
 * (10 departments, 50 work centers, 2,000 machines, 8,000 tasks, 2,000 history records,
 * 20,000 audit lines). Every page is then opened as each role, and two things are measured:
 *
 *   1. how many SQL statements the page sent. This is the number that matters: it must stay
 *      small and must NOT grow with the size of the business (a page that sends one query per
 *      row is the classic "N+1" mistake);
 *   2. how long the page took, with a generous limit so a slow laptop does not fail the build.
 *
 * All of it happens inside one transaction that is rolled back, so the other tests never see
 * this data. The results are also written to target/scale-report.txt.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ThousandAccountsTests {

    static final int DEPARTMENTS = 10, WORK_CENTERS_PER_DEPARTMENT = 5, MACHINES_PER_WORK_CENTER = 40;
    static final int ACCOUNTS = 1_000, AUDIT_LINES = 20_000;
    /** The most SQL statements any one page may send, whatever the size of the business. */
    static final int MAX_STATEMENTS = 15;
    static final long MAX_MILLIS = 2_000;

    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired UserDetailsService logins;
    @Autowired com.torquebook.accounts.UserImportService importer;

    private Business shop;
    private final List<WorkCenter> workCenters = new ArrayList<>();
    private final List<Equipment> machines = new ArrayList<>();
    private Long anOpenTask, aRecord, aCard, aUser;

    private void buildABigBusiness() {
        Instant now = Instant.now();
        LocalDate today = LocalDate.now();
        shop = new Business("Scale Test Co");
        em.persist(shop);
        AppUser admin = new AppUser(shop, "scale.admin", "h", "Scale Admin", Role.ADMINISTRATOR);
        em.persist(admin);
        int accounts = 1;
        List<List<AppUser>> crews = new ArrayList<>();
        for (int d = 1; d <= DEPARTMENTS; d++) {
            Department dept = new Department(shop, "Scale Dept " + d);
            em.persist(dept);
            em.persist(new AppUser(shop, "scale.manager." + d, "h", "Manager " + d, Role.DEPARTMENT_MANAGER, dept, null));
            accounts++;
            for (int w = 1; w <= WORK_CENTERS_PER_DEPARTMENT; w++) {
                WorkCenter wc = new WorkCenter(shop, dept, "Scale WC " + d + "-" + w);
                em.persist(wc);
                workCenters.add(wc);
                em.persist(new AppUser(shop, "scale.super." + d + "." + w, "h", "Supervisor " + d + "-" + w,
                        Role.WORK_CENTER_SUPERVISOR, dept, wc));
                accounts++;
                crews.add(new ArrayList<>());
            }
        }
        for (int i = 0; accounts < ACCOUNTS; i++, accounts++) {     // everyone else is a Technician
            WorkCenter wc = workCenters.get(i % workCenters.size());
            AppUser tech = new AppUser(shop, "scale.tech." + i, "h", "Technician " + i, Role.TECHNICIAN, wc.getDepartment(), wc);
            em.persist(tech);
            crews.get(i % workCenters.size()).add(tech);
        }
        List<TaskCard> cards = new ArrayList<>();
        for (int c = 1; c <= 4; c++) {
            TaskCard card = new TaskCard(shop, "SC-" + c, "Scale Card " + c, null, Frequency.MONTHLY, 30, null, null, "Take care.");
            card.addStep("Do the work.");
            em.persist(card);
            cards.add(card);
        }
        MaintenanceTask open = null;
        MaintenanceRecord record = null;
        for (int w = 0; w < workCenters.size(); w++) {
            WorkCenter wc = workCenters.get(w);
            List<AppUser> crew = crews.get(w);
            for (int m = 0; m < MACHINES_PER_WORK_CENTER; m++) {
                Equipment machine = new Equipment(shop, wc, "Scale Machine", "SM-" + w + "-" + m, null, null, null);
                em.persist(machine);
                machines.add(machine);
                AppUser tech = crew.get(m % crew.size());
                // One finished task with its history record, then three open ones (one overdue).
                MaintenanceTask done = new MaintenanceTask(machine, cards.get(0), today.minusDays(40), admin, now);
                em.persist(done);
                record = new MaintenanceRecord(done, tech, now.minusSeconds(m * 60L), "Done.");
                em.persist(record);
                done.complete();
                for (int c = 1; c <= 3; c++) {
                    open = new MaintenanceTask(machine, cards.get(c), today.plusDays(c * 5L - 7), admin, now);
                    open.assign(tech, admin, now);
                    em.persist(open);
                }
            }
        }
        for (int i = 0; i < AUDIT_LINES; i++) {
            em.persist(new AuditEvent(shop, now.minusSeconds(i), "scale.tech." + (i % 900), AuditAction.LOGIN, "Logged in."));
        }
        em.flush();
        anOpenTask = open.getId();
        aRecord = record.getId();
        aCard = cards.get(1).getId();
        aUser = crews.get(0).get(0).getId();
        em.clear();
        assertThat(accounts).isEqualTo(ACCOUNTS);
    }

    @Test
    void everyPageStaysFastAndSendsFewQueriesWithAThousandAccounts() throws Exception {
        buildABigBusiness();
        assertThat(em.createQuery("select count(u) from AppUser u where u.business = :b", Long.class)
                .setParameter("b", shop).getSingleResult()).isEqualTo(1_000);
        Long machine = machines.get(machines.size() - 1).getId();

        List<String> adminPages = List.of("/dashboard", "/org", "/org/departments", "/org/work-centers", "/org/people",
                "/org/people?q=technician+77&page=1", "/equipment", "/equipment?q=sm-49&page=1", "/equipment/" + machine,
                "/equipment/new", "/equipment/" + machine + "/edit", "/equipment/" + machine + "/history",
                "/tasks", "/tasks?show=all&q=scale&page=100", "/tasks/mine", "/tasks/" + anOpenTask,
                "/tasks/" + anOpenTask + "/assign", "/tasks/new?equipmentId=" + machine, "/task-cards", "/task-cards/" + aCard,
                "/history", "/history?q=sm-1&page=3", "/history/" + aRecord,
                "/admin/users", "/admin/users?q=tech.9&page=2", "/admin/users/new", "/admin/users/import", "/admin/users/" + aUser + "/edit",
                "/admin/audit", "/admin/audit?q=tech.5&action=LOGIN&page=40", "/account/password");
        List<String> scopedPages = List.of("/dashboard", "/org/people", "/equipment", "/tasks", "/tasks/mine", "/history",
                "/task-cards");
        List<String> technicianPages = List.of("/dashboard", "/equipment", "/tasks", "/tasks/mine", "/history", "/task-cards");

        StringBuilder report = new StringBuilder("Scale check: " + ACCOUNTS + " accounts, " + workCenters.size()
                + " work centers, " + machines.size() + " machines, " + machines.size() * 4 + " tasks, "
                + AUDIT_LINES + " audit lines\n\n");
        measure(report, "scale.admin", adminPages);
        measure(report, "scale.manager.3", scopedPages);
        measure(report, "scale.super.3.2", scopedPages);
        measure(report, "scale.tech.77", technicianPages);
        Files.createDirectories(Path.of("target"));
        Files.writeString(Path.of("target/scale-report.txt"), report);
        System.out.println(report);
    }

    /**
     * Getting a thousand people IN: four pastes of 250 lines. Each paste hashes 250 passwords,
     * which is the slow part by design, so this checks it stays well inside a browser's patience.
     */
    @Test
    void aThousandAccountsCanBeImportedInFourPastes() {
        Business demo = em.createQuery("select u.business from AppUser u where u.username = 'demo.admin'", Business.class)
                .getSingleResult();
        AppUser admin = em.createQuery("select u from AppUser u where u.username = 'demo.admin'", AppUser.class).getSingleResult();
        long before = count(demo);
        long slowest = 0;
        for (int batch = 0; batch < 4; batch++) {
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < com.torquebook.accounts.UserImportService.MAX_ROWS; i++) {
                String place = switch (i % 3) { case 0 -> "Bay A"; case 1 -> "Bay B"; default -> "Building Systems"; };
                text.append("bulk.").append(batch).append('.').append(i).append("\tBulk Person\tTechnician\t").append(place).append('\n');
            }
            long start = System.nanoTime();
            assertThat(importer.importUsers(admin, text.toString())).hasSize(250);
            slowest = Math.max(slowest, (System.nanoTime() - start) / 1_000_000);
        }
        em.flush();
        assertThat(count(demo)).isEqualTo(before + 1_000);
        assertThat(slowest).as("slowest paste of 250, in ms").isLessThan(30_000);
        System.out.println("Importing 1,000 accounts in 4 pastes: slowest paste took " + slowest + " ms");
    }

    private long count(Business b) {
        return em.createQuery("select count(u) from AppUser u where u.business = :b", Long.class)
                .setParameter("b", b).getSingleResult();
    }

    private void measure(StringBuilder report, String username, List<String> pages) throws Exception {
        Statistics stats = em.unwrap(Session.class).getSessionFactory().getStatistics();
        stats.setStatisticsEnabled(true);
        var who = user(logins.loadUserByUsername(username));
        mvc.perform(get("/dashboard").with(who));                      // warm-up: templates compile on first use
        report.append(String.format("%-18s %-48s %10s %8s%n", "user", "page", "statements", "ms"));
        List<String> problems = new ArrayList<>();
        for (String page : pages) {
            em.clear();
            stats.clear();
            long start = System.nanoTime();
            MvcResult result = mvc.perform(get(page).with(who)).andReturn();
            long millis = (System.nanoTime() - start) / 1_000_000;
            long statements = stats.getPrepareStatementCount();
            report.append(String.format("%-18s %-48s %10d %8d%n", username, page, statements, millis));
            if (result.getResponse().getStatus() != 200) problems.add(page + " answered " + result.getResponse().getStatus());
            if (statements > MAX_STATEMENTS) problems.add(page + " sent " + statements + " SQL statements");
            if (millis > MAX_MILLIS) problems.add(page + " took " + millis + " ms");
        }
        report.append('\n');
        assertThat(problems).as(username + "\n" + report).isEmpty();
    }
}
