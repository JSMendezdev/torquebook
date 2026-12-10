package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.Frequency;
import com.torquebook.domain.MaintenanceRecordRepository;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.TaskStatus;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;

/**
 * Step 11: completing a task schedules the next one for the same machine and card, due one
 * interval of the card's frequency after the day the work was done.
 * Seeded cards: TC-001 monthly, TC-002 and TC-003 quarterly, TC-004 weekly.
 */
class NextTaskTests extends TaskTestBase {

    @Autowired CompletionService completion;
    @Autowired MaintenanceRecordRepository records;
    @Autowired UserDetailsService accounts;
    @Autowired JdbcTemplate jdbc;

    private MaintenanceTask next(MaintenanceTask completed) {
        em.flush();
        em.clear();
        return tasks.findByGeneratedFromAndBusiness(completed, demo).orElseThrow();
    }

    // ================= the interval =================

    @Test
    void eachFrequencyAddsItsOwnIntervalAndMonthEndsAreHandled() {
        LocalDate day = LocalDate.of(2026, 12, 10);
        assertThat(Frequency.WEEKLY.nextAfter(day)).isEqualTo(LocalDate.of(2026, 12, 17));
        assertThat(Frequency.MONTHLY.nextAfter(day)).isEqualTo(LocalDate.of(2027, 1, 10));
        assertThat(Frequency.QUARTERLY.nextAfter(day)).isEqualTo(LocalDate.of(2027, 3, 10));
        assertThat(Frequency.SEMIANNUAL.nextAfter(day)).isEqualTo(LocalDate.of(2027, 6, 10));
        assertThat(Frequency.ANNUAL.nextAfter(day)).isEqualTo(LocalDate.of(2027, 12, 10));
        // No February 30th: the last day of the month is used instead.
        assertThat(Frequency.MONTHLY.nextAfter(LocalDate.of(2027, 1, 31))).isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(Frequency.ANNUAL.nextAfter(LocalDate.of(2028, 2, 29))).isEqualTo(LocalDate.of(2029, 2, 28));
    }

    // ================= what is created =================

    @Test
    void completingCreatesOneOpenUnassignedTaskForTheSameMachineAndCard() {
        MaintenanceTask done = scheduled(compressor, tc001, -6);          // overdue, monthly card
        taskService.assign(supervisor, done.getId(), tech.getId());
        long before = tasks.count();
        completion.complete(tech, done.getId(), "Done late.");
        MaintenanceTask n = next(done);
        assertThat(tasks.count()).isEqualTo(before + 1);
        assertThat(n.getStatus()).isEqualTo(TaskStatus.OPEN);
        assertThat(n.getEquipment().getId()).isEqualTo(compressor.getId());
        assertThat(n.getTaskCard().getId()).isEqualTo(tc001.getId());
        assertThat(n.getBusiness().getId()).isEqualTo(demo.getId());
        // Counted from TODAY, the day the work was done, not from the missed due date.
        assertThat(n.getDueDate()).isEqualTo(today.plusMonths(1));
        assertThat(n.getAssignedTo()).isNull();
        assertThat(n.getGeneratedFromId()).isEqualTo(done.getId());
        assertThat(n.getCreatedBy().getUsername()).isEqualTo("demo.tech");
        assertThat(fresh(done).getGeneratedFromId()).isNull();            // a hand-scheduled task has no predecessor
    }

    @Test
    void theDueDateFollowsTheCardsFrequency() {
        MaintenanceTask weekly = scheduled(pump, tc004, 1);
        MaintenanceTask quarterly = scheduled(generator, tc002, 1);
        completion.complete(admin, weekly.getId(), null);
        completion.complete(admin, quarterly.getId(), null);
        assertThat(next(weekly).getDueDate()).isEqualTo(today.plusWeeks(1));
        assertThat(next(quarterly).getDueDate()).isEqualTo(today.plusMonths(3));
    }

    @Test
    void theChainContinuesWhenTheNextTaskIsCompletedToo() {
        MaintenanceTask first = scheduled(pump, tc004, 0);
        completion.complete(admin, first.getId(), null);
        MaintenanceTask second = next(first);
        completion.complete(admin, second.getId(), null);
        MaintenanceTask third = next(second);
        assertThat(third.getGeneratedFromId()).isEqualTo(second.getId());
        assertThat(third.isOpen()).isTrue();
        assertThat(records.countByMaintenanceTask(first)).isEqualTo(1);
        assertThat(records.countByMaintenanceTask(second)).isEqualTo(1);
    }

    @Test
    void aRetiredCardGetsNoNextTask() {
        MaintenanceTask done = scheduled(compressor, tc001, 2);
        em.flush();
        jdbc.update("UPDATE task_card SET status = 'RETIRED' WHERE id = ?", tc001.getId());
        em.clear();
        long before = tasks.count();
        completion.complete(admin, done.getId(), null);
        em.flush();
        em.clear();
        assertThat(tasks.count()).isEqualTo(before);
        assertThat(tasks.findByGeneratedFromAndBusiness(done, demo)).isEmpty();
        assertThat(fresh(done).getStatus()).isEqualTo(TaskStatus.COMPLETED);
    }

    @Test
    void aRefusedCompletionCreatesNothing() {
        MaintenanceTask notMine = scheduled(pump, tc004, 2);              // Bay B, not assigned to demo.tech
        long before = tasks.count();
        assertThatThrownBy(() -> completion.complete(tech, notMine.getId(), null)).isInstanceOf(TaskNotFoundException.class);
        assertThatThrownBy(() -> completion.complete(manager, notMine.getId(), null))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        assertThat(tasks.count()).isEqualTo(before);
    }

    @Test
    void theNextTaskCanBeAssignedCancelledAndThenScheduledByHand() {
        MaintenanceTask done = scheduled(compressor, tc001, 2);
        completion.complete(supervisor, done.getId(), null);
        MaintenanceTask n = next(done);
        assertThat(taskService.assign(supervisor, n.getId(), tech.getId()).getAssignedTo().getId()).isEqualTo(tech.getId());
        assertThatThrownBy(() -> scheduled(compressor, tc001, 9)).isInstanceOf(TaskRuleException.class);
        taskService.cancel(supervisor, n.getId());
        assertThat(scheduled(compressor, tc001, 9).getGeneratedFromId()).isNull();
    }

    @Test
    void theNextTaskFollowsTheUsualScopeRules() {
        MaintenanceTask done = scheduled(compressor, tc001, 2);
        taskService.assign(supervisor, done.getId(), tech.getId());
        completion.complete(tech, done.getId(), null);
        MaintenanceTask n = next(done);
        assertThat(taskService.canSee(supervisor, n)).isTrue();
        assertThat(taskService.canSee(manager, n)).isTrue();
        // Unassigned, so the Technician who did the work does not see it until it is given to them.
        assertThat(taskService.canSee(tech, n)).isFalse();
        assertThat(completion.nextTaskAfter(tech, fresh(done))).isEmpty();
        assertThat(completion.nextTaskAfter(supervisor, fresh(done))).isPresent();
        assertThat(completion.nextTaskAfter(foreignAdmin, fresh(done))).isEmpty();
    }

    // ================= the pages =================

    @Test
    void thePagesSayWhatWillHappenAndLinkTheTwoTasks() throws Exception {
        MaintenanceTask done = scheduled(compressor, tc001, 2);
        var sup = user(accounts.loadUserByUsername("demo.supervisor"));
        mvc.perform(get("/tasks/" + done.getId() + "/complete").with(sup)).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"next-note\"")))
                .andExpect(content().string(containsString("monthly")));
        mvc.perform(post("/tasks/" + done.getId() + "/complete").with(csrf()).with(sup).param("notes", "ok"))
                .andExpect(flash().attribute("message",
                        "Completion recorded. The next one is scheduled for " + today.plusMonths(1) + "."));
        MaintenanceTask n = next(done);
        mvc.perform(get("/tasks/" + done.getId()).with(sup)).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"next-task-link\" href=\"/tasks/" + n.getId() + "\"")));
        mvc.perform(get("/tasks/" + n.getId()).with(sup)).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"generated-from\"")))
                .andExpect(content().string(containsString("href=\"/tasks/" + done.getId() + "\"")))
                .andExpect(content().string(containsString("Sam Supervisor")));
        // A task scheduled by hand keeps the plain "Scheduled by" row.
        mvc.perform(get("/tasks/" + done.getId()).with(sup))
                .andExpect(content().string(not(containsString("id=\"generated-from\""))));
    }

    @Test
    void aTechnicianIsNotToldAboutANextTaskTheyCannotOpen() throws Exception {
        MaintenanceTask done = scheduled(compressor, tc001, 2);
        taskService.assign(supervisor, done.getId(), tech.getId());
        var me = user(accounts.loadUserByUsername("demo.tech"));
        mvc.perform(post("/tasks/" + done.getId() + "/complete").with(csrf()).with(me))
                .andExpect(flash().attribute("message", "Completion recorded."));
        MaintenanceTask n = next(done);
        mvc.perform(get("/tasks/" + done.getId()).with(me)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("id=\"next-task-link\""))));
        mvc.perform(get("/tasks/" + n.getId()).with(me)).andExpect(status().isNotFound());
    }

    @Test
    void aSecondClickCreatesNoSecondNextTask() throws Exception {
        MaintenanceTask done = scheduled(compressor, tc001, 2);
        var sup = user(accounts.loadUserByUsername("demo.supervisor"));
        mvc.perform(post("/tasks/" + done.getId() + "/complete").with(csrf()).with(sup));
        long after = tasks.count();
        mvc.perform(post("/tasks/" + done.getId() + "/complete").with(csrf()).with(sup))
                .andExpect(flash().attribute("error", "This task has already been completed."));
        assertThat(tasks.count()).isEqualTo(after);
    }
}
