package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.MaintenanceTask;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** The seeded sample tasks: due dates are relative to today, so some are always overdue and some upcoming. */
@SpringBootTest
@Transactional
class TaskSeedTests {

    @Autowired MaintenanceTaskService taskService;
    @Autowired AppUserRepository users;

    @Test
    void sampleTasksAlwaysIncludeOverdueAndUpcomingWork() {
        AppUser admin = users.findByUsername("demo.admin").orElseThrow();
        LocalDate today = taskService.today();
        List<MaintenanceTask> open = taskService.listVisibleTo(admin, "", TaskFilter.OPEN, 0).getContent();
        assertThat(open).hasSize(4);
        assertThat(open).filteredOn(t -> t.isOverdue(today)).hasSizeGreaterThanOrEqualTo(1);
        assertThat(open).filteredOn(t -> t.getDueDate().isAfter(today)).hasSizeGreaterThanOrEqualTo(1);
        assertThat(open).extracting(t -> t.getEquipment().getEquipmentCode() + "/" + t.getTaskCard().getCardCode()
                        + "/" + java.time.temporal.ChronoUnit.DAYS.between(today, t.getDueDate()))
                .containsExactly("EQ-003/TC-003/-10", "EQ-004/TC-004/-3", "EQ-001/TC-001/5", "EQ-002/TC-002/30");
        assertThat(taskService.listVisibleTo(admin, "", TaskFilter.OVERDUE, 0).getTotalElements()).isEqualTo(2);
    }

    /** Demo data fix (2026-11-15): every work center with a seeded task has a Technician. */
    @Test
    void everySeededTaskHasSomebodyItCanBeAssignedTo() {
        AppUser admin = users.findByUsername("demo.admin").orElseThrow();
        for (MaintenanceTask t : taskService.listVisibleTo(admin, "", TaskFilter.OPEN, 0).getContent()) {
            assertThat(taskService.assigneeOptionsFor(admin, t))
                    .as("people who can be given the task on %s", t.getEquipment().getEquipmentCode())
                    .isNotEmpty();
        }
    }

    @Test
    void eachDemoRoleHasSomethingSensibleToSee() {
        AppUser manager = users.findByUsername("demo.manager").orElseThrow();
        AppUser supervisor = users.findByUsername("demo.supervisor").orElseThrow();
        AppUser tech = users.findByUsername("demo.tech").orElseThrow();
        assertThat(taskService.listVisibleTo(manager, "", TaskFilter.OPEN, 0).getTotalElements()).isEqualTo(2);
        assertThat(taskService.listVisibleTo(manager, "", TaskFilter.OVERDUE, 0).getTotalElements()).isEqualTo(1);
        assertThat(taskService.listVisibleTo(supervisor, "", TaskFilter.OPEN, 0).getTotalElements()).isEqualTo(1);
        assertThat(taskService.listVisibleTo(tech, "", TaskFilter.ALL, 0).getTotalElements()).isZero();
    }
}
