package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.MaintenanceRecord;
import com.torquebook.domain.MaintenanceRecordRepository;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.Role;
import com.torquebook.domain.TaskStatus;
import com.torquebook.equipment.EquipmentInput;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;

/**
 * Part 7A: the completion rules at the service.
 *
 * Tasks: mine (compressor, Bay A, assigned to tech), sameBayOtherPersons (lift, Bay A,
 * assigned to techA2), sameBayUnassigned (compressor, Bay A, card TC-002), bayBTask (pump,
 * assigned to techB), facilitiesTask (generator, unassigned), foreign (another business).
 * People: supervisor and tech are in Bay A (seeded). Added here: techA2 (Bay A), techB (Bay B).
 */
class CompletionServiceTests extends TaskTestBase {

    @Autowired CompletionService completion;
    @Autowired MaintenanceRecordRepository records;
    @Autowired JdbcTemplate jdbc;

    Equipment lift;
    MaintenanceTask mine, sameBayOtherPersons, sameBayUnassigned, bayBTask, facilitiesTask, foreign;
    AppUser techA2, techB;

    @BeforeEach
    void tasksAndPeople() {
        lift = add(bayA, "Vehicle Lift", "LF-1");
        techA2 = users.save(new AppUser(demo, "tech.a2", "h", "Avery BayA", Role.TECHNICIAN, bayA.getDepartment(), bayA));
        techB = users.save(new AppUser(demo, "tech.b", "h", "Blake BayB", Role.TECHNICIAN, bayB.getDepartment(), bayB));
        mine = scheduled(compressor, tc001, 5);
        sameBayOtherPersons = scheduled(lift, tc001, 2);
        sameBayUnassigned = scheduled(compressor, tc002, -4);
        bayBTask = scheduled(pump, tc004, -3);
        facilitiesTask = scheduled(generator, tc002, 30);
        foreign = foreignTask();
        taskService.assign(admin, mine.getId(), tech.getId());
        taskService.assign(admin, sameBayOtherPersons.getId(), techA2.getId());
        taskService.assign(admin, bayBTask.getId(), techB.getId());
    }

    private void refusedAs404(AppUser who, MaintenanceTask... forbidden) {
        long before = records.count();
        for (MaintenanceTask t : forbidden) {
            assertThatThrownBy(() -> completion.complete(who, t.getId(), "should not be saved"))
                    .as("%s completing task %s", who.getUsername(), t.getId())
                    .isInstanceOf(TaskNotFoundException.class);
            assertThat(fresh(t).getStatus()).isEqualTo(TaskStatus.OPEN);
        }
        assertThat(records.count()).isEqualTo(before);   // nothing was written
    }

    // ================= who may record a completion, and where =================

    @Test
    void technicianCompletesATaskAssignedToThem() {
        MaintenanceRecord r = completion.complete(tech, mine.getId(), "Belt was worn; replaced.");
        assertThat(r.getCompletedBy().getUsername()).isEqualTo("demo.tech");
        assertThat(fresh(mine).getStatus()).isEqualTo(TaskStatus.COMPLETED);
        assertThat(records.countByMaintenanceTask(mine)).isEqualTo(1);
    }

    @Test
    void technicianCannotCompleteATaskThatIsNotAssignedToThem() {
        // another person's task in the same bay, an unassigned task in the same bay,
        // another work center, another department, another business
        refusedAs404(tech, sameBayOtherPersons, sameBayUnassigned, bayBTask, facilitiesTask, foreign);
        refusedAs404(techB, mine);
    }

    @Test
    void technicianLosesTheRightWhenTheTaskIsReassigned() {
        taskService.assign(supervisor, mine.getId(), techA2.getId());
        refusedAs404(tech, mine);
        assertThat(completion.complete(techA2, mine.getId(), null).getCompletedBy().getUsername()).isEqualTo("tech.a2");
    }

    @Test
    void supervisorCompletesAnyOpenTaskInOwnWorkCenter() {
        completion.complete(supervisor, sameBayUnassigned.getId(), null);     // nobody assigned
        completion.complete(supervisor, sameBayOtherPersons.getId(), null);   // assigned to someone else
        completion.complete(supervisor, mine.getId(), null);
        assertThat(records.count()).isEqualTo(3);
        assertThat(records.findByMaintenanceTaskAndBusiness(mine, demo).orElseThrow().getCompletedBy().getUsername())
                .isEqualTo("demo.supervisor");   // recorded under the supervisor's name, not the assignee's
        assertThat(fresh(mine).getAssignedTo().getUsername()).isEqualTo("demo.tech");   // the assignee is kept
    }

    @Test
    void supervisorCannotCompleteOutsideOwnWorkCenter() {
        refusedAs404(supervisor, bayBTask, facilitiesTask, foreign);   // sibling bay, other department, other business
    }

    @Test
    void administratorCompletesAnyTaskOfOwnBusinessUnderOwnName() {
        for (MaintenanceTask t : new MaintenanceTask[] {mine, bayBTask, facilitiesTask}) {
            assertThat(completion.complete(admin, t.getId(), null).getCompletedBy().getUsername()).isEqualTo("demo.admin");
        }
        refusedAs404(admin, foreign);                                  // never another business
        refusedAs404(foreignAdmin, sameBayUnassigned, sameBayOtherPersons);   // still open, and not theirs
    }

    @Test
    void departmentManagerMayNeverRecordACompletion() {
        long before = records.count();
        // own department, another department, another business, an unknown id: always 403, never a hint
        for (Long id : new Long[] {mine.getId(), bayBTask.getId(), facilitiesTask.getId(), foreign.getId(), 999_999_999L}) {
            assertThatThrownBy(() -> completion.complete(manager, id, "no")).isInstanceOf(AccessDeniedException.class);
        }
        assertThat(records.count()).isEqualTo(before);
        assertThat(fresh(mine).getStatus()).isEqualTo(TaskStatus.OPEN);
        assertThat(completion.mayComplete(manager, mine)).isFalse();
    }

    @Test
    void unknownAndMissingIdsAreNotFound() {
        assertThatThrownBy(() -> completion.complete(admin, 999_999_999L, null)).isInstanceOf(TaskNotFoundException.class);
        assertThatThrownBy(() -> completion.complete(admin, null, null)).isInstanceOf(TaskNotFoundException.class);
        assertThatThrownBy(() -> completion.requireCompletable(tech, sameBayUnassigned.getId()))
                .isInstanceOf(TaskNotFoundException.class);
    }

    @Test
    void mayCompleteAnswersPerRole() {
        assertThat(completion.mayComplete(admin, mine)).isTrue();
        assertThat(completion.mayComplete(admin, facilitiesTask)).isTrue();
        assertThat(completion.mayComplete(admin, foreign)).isFalse();
        assertThat(completion.mayComplete(supervisor, sameBayUnassigned)).isTrue();
        assertThat(completion.mayComplete(supervisor, bayBTask)).isFalse();
        assertThat(completion.mayComplete(tech, mine)).isTrue();
        assertThat(completion.mayComplete(tech, sameBayUnassigned)).isFalse();
        assertThat(completion.mayComplete(tech, sameBayOtherPersons)).isFalse();
    }

    // ================= what the record stores =================

    @Test
    void theRecordStoresCardWorkCenterPersonAndTime() {
        Instant before = Instant.now();
        MaintenanceRecord saved = completion.complete(tech, mine.getId(), "Done.");
        em.flush();
        em.clear();
        MaintenanceRecord r = records.findByMaintenanceTaskAndBusiness(mine, demo).orElseThrow();
        assertThat(r.getId()).isEqualTo(saved.getId());
        assertThat(r.getBusiness().getId()).isEqualTo(demo.getId());
        assertThat(r.getEquipment().getEquipmentCode()).isEqualTo("EQ-001");
        assertThat(r.getWorkCenter().getName()).isEqualTo("Bay A");
        assertThat(r.getTaskCard().getId()).isEqualTo(tc001.getId());
        assertThat(r.getCardCode()).isEqualTo("TC-001");
        assertThat(r.getCardTitle()).isEqualTo(tc001.getTitle());
        assertThat(r.getCardRevision()).isEqualTo(tc001.getRevision());
        assertThat(r.getCompletedBy().getUsername()).isEqualTo("demo.tech");
        assertThat(r.getCompletedAt()).isBetween(before.minusSeconds(1), Instant.now().plusSeconds(1));
        assertThat(r.getNotes()).isEqualTo("Done.");
    }

    @Test
    void theRecordKeepsTheCardTextAndWorkCenterOfTheDayTheWorkWasDone() {
        String title = tc001.getTitle();
        int revision = tc001.getRevision();
        completion.complete(tech, mine.getId(), null);
        completion.complete(supervisor, sameBayUnassigned.getId(), null);
        cancelNextTasks();                                                   // the compressor now has no open task
        em.flush();
        // Later the card is revised and the machine moves to Bay B.
        jdbc.update("UPDATE task_card SET title = 'Rewritten Title', revision = revision + 1 WHERE id = ?", tc001.getId());
        service.update(admin, compressor.getId(), bayB.getId(),
                new EquipmentInput(compressor.getName(), compressor.getEquipmentCode(), null, null, null), "ACTIVE");
        em.flush();
        em.clear();
        MaintenanceRecord r = records.findByMaintenanceTaskAndBusiness(mine, demo).orElseThrow();
        assertThat(r.getCardTitle()).isEqualTo(title);
        assertThat(r.getCardRevision()).isEqualTo(revision);
        assertThat(r.getTaskCard().getTitle()).isEqualTo("Rewritten Title");   // the card itself did change
        assertThat(r.getWorkCenter().getName()).isEqualTo("Bay A");
        assertThat(r.getEquipment().getWorkCenter().getName()).isEqualTo("Bay B");
    }

    // ================= only open tasks, and only once =================

    @Test
    void submittingTwiceCreatesOnlyOneRecord() {
        completion.complete(tech, mine.getId(), "first");
        assertThatThrownBy(() -> completion.complete(tech, mine.getId(), "second"))
                .isInstanceOf(TaskRuleException.class).hasMessage("This task has already been completed.");
        assertThatThrownBy(() -> completion.complete(admin, mine.getId(), "third"))
                .isInstanceOf(TaskRuleException.class);
        assertThat(records.countByMaintenanceTask(mine)).isEqualTo(1);
        assertThat(records.findByMaintenanceTaskAndBusiness(mine, demo).orElseThrow().getNotes()).isEqualTo("first");
    }

    @Test
    void aCancelledTaskCannotBeCompleted() {
        taskService.cancel(admin, mine.getId());
        assertThatThrownBy(() -> completion.complete(tech, mine.getId(), null))
                .isInstanceOf(TaskRuleException.class).hasMessage("Only an open task can be completed.");
        assertThat(records.count()).isZero();
        assertThat(fresh(mine).getStatus()).isEqualTo(TaskStatus.CANCELLED);
    }

    @Test
    void tasksOfARetiredMachineCannotBeCompleted() {
        service.retire(admin, compressor.getId());          // cancels the machine's open tasks
        assertThatThrownBy(() -> completion.complete(admin, mine.getId(), null)).isInstanceOf(TaskRuleException.class);
        assertThat(records.count()).isZero();
    }

    @Test
    void aCompletedTaskCanNoLongerBeCancelledOrAssigned() {
        completion.complete(tech, mine.getId(), null);
        assertThatThrownBy(() -> taskService.cancel(admin, mine.getId())).isInstanceOf(TaskRuleException.class);
        assertThatThrownBy(() -> taskService.assign(admin, mine.getId(), techA2.getId())).isInstanceOf(TaskRuleException.class);
        assertThatThrownBy(() -> taskService.unassign(admin, mine.getId())).isInstanceOf(TaskRuleException.class);
        assertThat(fresh(mine).getStatus()).isEqualTo(TaskStatus.COMPLETED);
    }

    @Test
    void completingSchedulesTheNextTaskSoTheCardCannotBeScheduledTwice() {
        completion.complete(tech, mine.getId(), null);
        // Step 11: the next task took the freed slot (details in NextTaskTests).
        assertThat(tasks.existsByEquipmentAndTaskCardAndStatus(compressor, tc001, TaskStatus.OPEN)).isTrue();
        assertThat(tasks.count()).isEqualTo(7);
        assertThatThrownBy(() -> scheduled(compressor, tc001, 30)).isInstanceOf(TaskRuleException.class);
        // Once that follow-up is cancelled, the card can be scheduled by hand again.
        cancelNextTasks();
        assertThat(scheduled(compressor, tc001, 30).isOpen()).isTrue();
    }

    @Test
    void aCompletedTaskStaysReadableToTheTechnicianButNoLongerOpensTheMachine() {
        completion.complete(tech, mine.getId(), null);
        assertThat(taskService.requireVisibleTo(tech, mine.getId()).getStatus()).isEqualTo(TaskStatus.COMPLETED);
        assertThat(taskService.listVisibleTo(tech, "", TaskFilter.COMPLETED, 0).getTotalElements()).isEqualTo(1);
        assertThat(taskService.listVisibleTo(tech, "", TaskFilter.OPEN, 0).getTotalElements()).isZero();
        assertThatThrownBy(() -> service.requireVisibleTo(tech, compressor.getId()))
                .isInstanceOf(com.torquebook.equipment.EquipmentNotFoundException.class);
    }

    // ================= notes =================

    @Test
    void notesAreOptionalAndTrimmed() {
        assertThat(completion.complete(tech, mine.getId(), "  tightened the belt \r\n ").getNotes())
                .isEqualTo("tightened the belt");
        assertThat(completion.complete(supervisor, sameBayUnassigned.getId(), null).getNotes()).isNull();
        assertThat(completion.complete(admin, bayBTask.getId(), "").getNotes()).isNull();
        assertThat(completion.complete(admin, facilitiesTask.getId(), "  \r\n \t ").getNotes()).isNull();
    }

    @Test
    void notesKeepLineBreaksInTheMiddle() {
        assertThat(completion.complete(tech, mine.getId(), "line one\r\nline two").getNotes())
                .isEqualTo("line one\nline two");
    }

    @Test
    void notesOfExactly2000CharactersAreAcceptedAnd2001Rejected() {
        assertThat(completion.complete(tech, mine.getId(), "x".repeat(2000)).getNotes()).hasSize(2000);
        assertThat(completion.complete(admin, bayBTask.getId(), "  " + "y".repeat(2000) + "  ").getNotes()).hasSize(2000);
        assertThatThrownBy(() -> completion.complete(admin, facilitiesTask.getId(), "z".repeat(2001)))
                .isInstanceOf(TaskRuleException.class).hasMessageContaining("2000");
        assertThat(fresh(facilitiesTask).getStatus()).isEqualTo(TaskStatus.OPEN);   // nothing was saved
        assertThat(records.countByMaintenanceTask(facilitiesTask)).isZero();
    }
}
