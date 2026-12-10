package com.torquebook.tasks;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Frequency;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.MaintenanceTaskRepository;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.TaskCardRepository;
import com.torquebook.equipment.EquipmentTestBase;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Shared data for the maintenance task tests, on top of the equipment test data
 * (compressor = Bay A, pump = Bay B, generator and fan = Building Systems, foreignLathe =
 * another business). Adds the four seeded cards and one card of the other business.
 * Every test starts with NO maintenance tasks, so each test controls its own.
 */
public abstract class TaskTestBase extends EquipmentTestBase {

    @Autowired protected MaintenanceTaskService taskService;
    @Autowired protected TaskCardService cardService;
    @Autowired protected MaintenanceTaskRepository tasks;
    @Autowired protected TaskCardRepository cards;
    @Autowired protected EntityManager em;

    protected TaskCard tc001, tc002, tc003, tc004, foreignCard;
    protected AppUser foreignAdmin;
    protected LocalDate today;

    @BeforeEach
    protected void loadTaskData() {
        tasks.deleteAllInBatch();
        tc001 = card("tc-001");
        tc002 = card("tc-002");
        tc003 = card("tc-003");
        tc004 = card("tc-004");
        foreignAdmin = users.findByUsername("foreign.admin").orElseThrow();
        foreignCard = cardService.create(foreignAdmin, new TaskCardInput("FC-1", "Foreign Procedure", null,
                Frequency.WEEKLY, 10, null, null, null, List.of("Foreign step.")));
        today = taskService.today();
    }

    protected TaskCard card(String codeKey) {
        return cards.findByBusinessAndCodeKey(demo, codeKey).orElseThrow();
    }

    protected String inDays(int days) {
        return today.plusDays(days).toString();
    }

    /** Schedules as the Administrator, due in the given number of days (negative = overdue). */
    protected MaintenanceTask scheduled(com.torquebook.domain.Equipment machine, TaskCard card, int dueInDays) {
        return taskService.schedule(admin, machine.getId(), card.getId(), inDays(dueInDays));
    }

    /**
     * Step 11 creates the next task automatically at every completion. Tests that then move
     * the machine, or schedule the same card again by hand, first clear those follow-ups away.
     */
    protected void cancelNextTasks() {
        for (MaintenanceTask t : tasks.findAll()) {
            if (t.isOpen() && t.getGeneratedFromId() != null) {
                t.cancel("cancelled by a test");
                tasks.saveAndFlush(t);
            }
        }
    }

    /** A task in the other business, written straight to the database. */
    protected MaintenanceTask foreignTask() {
        return tasks.saveAndFlush(new MaintenanceTask(foreignLathe, foreignCard, today.plusDays(3),
                foreignAdmin, java.time.Instant.now()));
    }

    /** Reads a task again from the database, ignoring anything cached in memory. */
    protected MaintenanceTask fresh(MaintenanceTask t) {
        em.flush();
        em.clear();
        return tasks.findById(t.getId()).orElseThrow();
    }
}
