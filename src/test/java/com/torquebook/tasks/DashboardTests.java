package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.MaintenanceRecord;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.Role;
import com.torquebook.equipment.EquipmentInput;
import com.torquebook.tasks.DashboardService.Dashboard;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Part 7C: the dashboard, scoped per role.
 *
 * Open tasks (days from today):
 *   Bay A:      compressor/TC-001 -2 (assigned to tech), compressor/TC-002 0 = due TODAY
 *               (unassigned), lift/TC-001 +3 (assigned to techA2)
 *   Bay B:      pump/TC-004 -1 (assigned to techB)
 *   Facilities: generator/TC-002 +10, fan/TC-003 -5
 *   another business: one task due +3
 */
class DashboardTests extends TaskTestBase {

    @Autowired DashboardService dashboards;
    @Autowired CompletionService completion;
    @Autowired UserDetailsService accounts;

    Equipment lift;
    AppUser techA2, techB;
    MaintenanceTask a1, a2, a3, b1, f1, f2, foreign;

    @BeforeEach
    void tasksAndPeople() {
        lift = add(bayA, "Vehicle Lift", "LF-1");
        techA2 = users.save(new AppUser(demo, "tech.a2", "h", "Avery BayA", Role.TECHNICIAN, bayA.getDepartment(), bayA));
        techB = users.save(new AppUser(demo, "tech.b", "h", "Blake BayB", Role.TECHNICIAN, bayB.getDepartment(), bayB));
        a1 = scheduled(compressor, tc001, -2);
        a2 = scheduled(compressor, tc002, 0);
        a3 = scheduled(lift, tc001, 3);
        b1 = scheduled(pump, tc004, -1);
        f1 = scheduled(generator, tc002, 10);
        f2 = scheduled(fan, tc003, -5);
        foreign = foreignTask();
        taskService.assign(admin, a1.getId(), tech.getId());
        taskService.assign(admin, a3.getId(), techA2.getId());
        taskService.assign(admin, b1.getId(), techB.getId());
    }

    private static List<Long> ids(Page<MaintenanceTask> page) {
        return page.getContent().stream().map(MaintenanceTask::getId).toList();
    }

    private static List<Long> taskIds(Page<MaintenanceRecord> page) {
        return page.getContent().stream().map(r -> r.getMaintenanceTask().getId()).toList();
    }

    private static List<Long> of(MaintenanceTask... tasks) {
        return java.util.Arrays.stream(tasks).map(MaintenanceTask::getId).toList();
    }

    // ================= overdue, upcoming, assigned to me: scope per role =================

    @Test
    void administratorSeesTheWholeBusinessAndNothingElse() {
        Dashboard d = dashboards.viewFor(admin);
        assertThat(ids(d.overdue())).isEqualTo(of(f2, a1, b1));        // most overdue first
        assertThat(ids(d.upcoming())).isEqualTo(of(a2, a3, f1));       // soonest first
        assertThat(d.overdue().getTotalElements()).isEqualTo(3);
        assertThat(d.upcoming().getTotalElements()).isEqualTo(3);
        assertThat(ids(d.mine())).isEmpty();
        assertThat(d.today()).isEqualTo(today);
        Dashboard other = dashboards.viewFor(foreignAdmin);            // the other business sees only its own
        assertThat(ids(other.overdue())).isEmpty();
        assertThat(ids(other.upcoming())).isEqualTo(of(foreign));
    }

    @Test
    void departmentManagerSeesOwnDepartmentOnly() {
        Dashboard d = dashboards.viewFor(manager);
        assertThat(ids(d.overdue())).isEqualTo(of(a1, b1));
        assertThat(ids(d.upcoming())).isEqualTo(of(a2, a3));
        assertThat(ids(d.mine())).isEmpty();
    }

    @Test
    void supervisorSeesOwnWorkCenterOnly() {
        Dashboard d = dashboards.viewFor(supervisor);
        assertThat(ids(d.overdue())).isEqualTo(of(a1));
        assertThat(ids(d.upcoming())).isEqualTo(of(a2, a3));
        assertThat(ids(d.mine())).isEmpty();
        taskService.assign(supervisor, a2.getId(), supervisor.getId());
        assertThat(ids(dashboards.viewFor(supervisor).mine())).isEqualTo(of(a2));
    }

    @Test
    void technicianSeesOnlyTasksAssignedToThem() {
        Dashboard d = dashboards.viewFor(tech);
        assertThat(ids(d.overdue())).isEqualTo(of(a1));
        assertThat(ids(d.upcoming())).isEmpty();        // a2 and a3 are in their bay, but not theirs
        assertThat(ids(d.mine())).isEqualTo(of(a1));
        Dashboard d2 = dashboards.viewFor(techA2);
        assertThat(ids(d2.overdue())).isEmpty();
        assertThat(ids(d2.upcoming())).isEqualTo(of(a3));
        assertThat(ids(d2.mine())).isEqualTo(of(a3));
        Dashboard dB = dashboards.viewFor(techB);
        assertThat(ids(dB.overdue())).isEqualTo(of(b1));
        assertThat(ids(dB.mine())).isEqualTo(of(b1));
    }

    @Test
    void aUserWithoutTheAssignmentTheirRoleNeedsSeesNothing() {
        AppUser lostManager = users.save(new AppUser(demo, "lost.manager", "h", "Lost Manager", Role.DEPARTMENT_MANAGER));
        AppUser lostSupervisor = users.save(new AppUser(demo, "lost.sup", "h", "Lost Supervisor",
                Role.WORK_CENTER_SUPERVISOR, bayA.getDepartment(), null));
        completion.complete(admin, a1.getId(), null);
        for (AppUser u : List.of(lostManager, lostSupervisor)) {
            Dashboard d = dashboards.viewFor(u);
            assertThat(d.overdue().getTotalElements() + d.upcoming().getTotalElements()
                    + d.mine().getTotalElements() + d.recent().getTotalElements()).as(u.getUsername()).isZero();
        }
    }

    // ================= what counts as overdue =================

    @Test
    void dueTodayIsUpcomingAndDueYesterdayIsOverdue() {
        MaintenanceTask yesterday = scheduled(lift, tc002, -1);
        MaintenanceTask tomorrow = scheduled(lift, tc003, 1);
        Dashboard d = dashboards.viewFor(supervisor);
        assertThat(ids(d.overdue())).containsExactly(a1.getId(), yesterday.getId()).doesNotContain(a2.getId());
        assertThat(ids(d.upcoming())).containsExactly(a2.getId(), tomorrow.getId(), a3.getId());   // a2 is due today
        // The dashboard and the task list agree on what is overdue.
        assertThat(taskService.listVisibleTo(supervisor, "", TaskFilter.OVERDUE, 0).getTotalElements())
                .isEqualTo(d.overdue().getTotalElements());
    }

    @Test
    void cancelledAndCompletedTasksLeaveTheOpenLists() {
        taskService.cancel(admin, f2.getId());
        completion.complete(tech, a1.getId(), null);
        Dashboard d = dashboards.viewFor(admin);
        assertThat(ids(d.overdue())).isEqualTo(of(b1));
        assertThat(ids(dashboards.viewFor(tech).mine())).isEmpty();
        assertThat(ids(dashboards.viewFor(tech).overdue())).isEmpty();
    }

    @Test
    void eachListIsCappedAndTheTotalIsStillCounted() {
        for (int i = 1; i <= 12; i++) {
            scheduled(add(bayA, "Spare Machine " + i, "SP-" + i), tc004, -20 - i);
        }
        Dashboard d = dashboards.viewFor(supervisor);
        assertThat(d.overdue().getContent()).hasSize(DashboardService.ROWS);
        assertThat(d.overdue().getTotalElements()).isEqualTo(13);
        assertThat(d.overdue().getContent().get(0).getEquipment().getEquipmentCode()).isEqualTo("SP-12");   // most overdue
    }

    // ================= recently completed =================

    @Test
    void recentlyCompletedIsScopedPerRoleNewestFirst() {
        completion.complete(tech, a1.getId(), "one");
        completion.complete(techB, b1.getId(), "two");
        completion.complete(admin, f2.getId(), "three");
        assertThat(taskIds(dashboards.viewFor(admin).recent())).isEqualTo(of(f2, b1, a1));
        assertThat(taskIds(dashboards.viewFor(manager).recent())).isEqualTo(of(b1, a1));
        assertThat(taskIds(dashboards.viewFor(supervisor).recent())).isEqualTo(of(a1));
        assertThat(taskIds(dashboards.viewFor(tech).recent())).isEqualTo(of(a1));
        assertThat(taskIds(dashboards.viewFor(techB).recent())).isEqualTo(of(b1));
        assertThat(taskIds(dashboards.viewFor(techA2).recent())).isEmpty();   // same bay as a1, but did not do it
        assertThat(dashboards.viewFor(foreignAdmin).recent().getTotalElements()).isZero();
    }

    @Test
    void aSupervisorSeesWorkTheyDidNotDoButATechnicianDoesNot() {
        completion.complete(supervisor, a3.getId(), null);    // assigned to techA2, done by the supervisor
        assertThat(taskIds(dashboards.viewFor(supervisor).recent())).isEqualTo(of(a3));
        assertThat(taskIds(dashboards.viewFor(techA2).recent())).isEmpty();
    }

    @Test
    void completedWorkStaysWithTheWorkCenterWhereItWasDone() {
        AppUser supB = users.save(new AppUser(demo, "sup.b", "h", "Sup BayB", Role.WORK_CENTER_SUPERVISOR,
                bayB.getDepartment(), bayB));
        completion.complete(tech, a1.getId(), null);
        completion.complete(supervisor, a2.getId(), null);
        cancelNextTasks();                                     // the compressor now has no open task
        service.update(admin, compressor.getId(), bayB.getId(),
                new EquipmentInput(compressor.getName(), compressor.getEquipmentCode(), null, null, null), "ACTIVE");
        em.flush();
        em.clear();
        assertThat(taskIds(dashboards.viewFor(supervisor).recent())).containsExactlyInAnyOrder(a1.getId(), a2.getId());
        assertThat(taskIds(dashboards.viewFor(supB).recent())).isEmpty();          // the new bay does not get old records
        assertThat(taskIds(dashboards.viewFor(manager).recent())).hasSize(2);      // the department's manager still does
        assertThat(taskIds(dashboards.viewFor(admin).recent())).hasSize(2);
    }

    // ================= the page =================

    private ResultActions dashboardAs(String username) throws Exception {
        return mvc.perform(get("/dashboard").with(user(accounts.loadUserByUsername(username)))).andExpect(status().isOk());
    }

    @Test
    void administratorPageShowsCountsAndEveryWorkCenter() throws Exception {
        completion.complete(admin, f2.getId(), "Fan cleaned.");
        dashboardAs("demo.admin")
                .andExpect(content().string(containsString("id=\"overdue-count\">2<")))
                // 3 scheduled here plus the next fan task that the completion created (Step 11).
                .andExpect(content().string(containsString("id=\"upcoming-count\">4<")))
                .andExpect(content().string(containsString("id=\"mine-count\">0<")))
                .andExpect(content().string(containsString("your whole business")))
                .andExpect(content().string(containsString("EQ-001 Shop Air Compressor")))
                .andExpect(content().string(containsString("EQ-004 Hydraulic Pump")))
                .andExpect(content().string(containsString("EQ-002 Backup Generator")))
                .andExpect(content().string(containsString("href=\"/tasks/" + a1.getId() + "\"")))
                .andExpect(content().string(containsString("OVERDUE")))
                .andExpect(content().string(containsString("id=\"recent-records\"")))
                .andExpect(content().string(containsString("TC-003 " + tc003.getTitle() + " (rev " + tc003.getRevision() + ")")))
                .andExpect(content().string(containsString("Alex Admin")))
                .andExpect(content().string(containsString("No open task is assigned to you.")))
                .andExpect(content().string(not(containsString("Foreign"))))
                .andExpect(content().string(not(containsString("FX-001"))));
    }

    @Test
    void managerPageShowsOwnDepartmentOnly() throws Exception {
        completion.complete(admin, f2.getId(), null);          // Facilities: not the manager's department
        dashboardAs("demo.manager")
                .andExpect(content().string(containsString("id=\"overdue-count\">2<")))
                .andExpect(content().string(containsString("id=\"upcoming-count\">2<")))
                .andExpect(content().string(containsString("your department, Shop Floor")))
                .andExpect(content().string(containsString("EQ-004 Hydraulic Pump")))
                .andExpect(content().string(not(containsString("EQ-002"))))
                .andExpect(content().string(not(containsString("EQ-003"))))
                .andExpect(content().string(containsString("No completed maintenance to show yet.")));
    }

    @Test
    void supervisorPageShowsOwnWorkCenterOnly() throws Exception {
        dashboardAs("demo.supervisor")
                .andExpect(content().string(containsString("id=\"overdue-count\">1<")))
                .andExpect(content().string(containsString("id=\"upcoming-count\">2<")))
                .andExpect(content().string(containsString("your work center, Bay A")))
                .andExpect(content().string(containsString("LF-1 Vehicle Lift")))
                .andExpect(content().string(containsString("(not assigned)")))
                .andExpect(content().string(not(containsString("EQ-004"))))
                .andExpect(content().string(not(containsString("EQ-002"))));
    }

    @Test
    void technicianPageNeverShowsAnotherPersonsTask() throws Exception {
        completion.complete(techA2, a3.getId(), "not the tech's work");
        dashboardAs("demo.tech")
                .andExpect(content().string(containsString("id=\"overdue-count\">1<")))
                .andExpect(content().string(containsString("id=\"upcoming-count\">0<")))
                .andExpect(content().string(containsString("id=\"mine-count\">1<")))
                .andExpect(content().string(containsString("the maintenance assigned to you")))
                .andExpect(content().string(containsString("EQ-001 Shop Air Compressor")))
                .andExpect(content().string(containsString("No open tasks are due today or later.")))
                .andExpect(content().string(containsString("No completed maintenance to show yet.")))
                .andExpect(content().string(not(containsString("LF-1"))))      // same bay, someone else's
                .andExpect(content().string(not(containsString("TC-002"))))    // same machine, unassigned
                .andExpect(content().string(not(containsString("EQ-004"))))
                .andExpect(content().string(not(containsString("Avery BayA"))));
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void aLongListLinksToTheFullList() throws Exception {
        for (int i = 1; i <= 12; i++) {
            scheduled(add(bayA, "Spare Machine " + i, "SP-" + i), tc004, -20 - i);
        }
        mvc.perform(get("/dashboard")).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"overdue-count\">13<")))
                .andExpect(content().string(containsString("href=\"/tasks?show=overdue\"")))
                .andExpect(content().string(containsString("SP-12 ")))
                .andExpect(content().string(not(containsString("SP-1 "))));    // the 11th and later are not shown
    }

    @Test
    @WithUserDetails("demo.admin")
    void anEmptyDashboardSaysSo() throws Exception {
        tasks.deleteAllInBatch();
        mvc.perform(get("/dashboard")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Nothing is overdue.")))
                .andExpect(content().string(containsString("No open tasks are due today or later.")))
                .andExpect(content().string(containsString("No open task is assigned to you.")))
                .andExpect(content().string(containsString("No completed maintenance to show yet.")))
                .andExpect(content().string(containsString("What your role allows")));
    }
}
