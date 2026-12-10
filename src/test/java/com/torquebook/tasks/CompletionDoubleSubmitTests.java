package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.EquipmentRepository;
import com.torquebook.domain.MaintenanceRecordRepository;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.MaintenanceTaskRepository;
import com.torquebook.domain.TaskCardRepository;
import com.torquebook.domain.TaskStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Part 7A: two "complete" requests for the same task at the same moment (a double click, or
 * two people). Each runs in its own thread and its own transaction, like two real requests,
 * so this test is NOT wrapped in a test transaction. Exactly one may succeed and exactly one
 * record may exist. The loser must get an ordinary message (TaskRuleException), not a crash.
 *
 * Because nothing is rolled back automatically here, the test removes its own rows at the
 * end with plain SQL. (The application itself has no way to delete a record.)
 */
@SpringBootTest
class CompletionDoubleSubmitTests {

    @Autowired CompletionService completion;
    @Autowired MaintenanceTaskService taskService;
    @Autowired MaintenanceRecordRepository records;
    @Autowired MaintenanceTaskRepository tasks;
    @Autowired AppUserRepository users;
    @Autowired EquipmentRepository equipment;
    @Autowired TaskCardRepository cards;
    @Autowired JdbcTemplate jdbc;

    @Test
    void twoRequestsAtTheSameMomentCreateExactlyOneRecord() throws Exception {
        AppUser admin = users.findByUsername("demo.admin").orElseThrow();
        AppUser supervisor = users.findByUsername("demo.supervisor").orElseThrow();
        Equipment compressor = equipment.findByBusinessAndCodeKey(admin.getBusiness(), "eq-001").orElseThrow();
        Long cardId = cards.findByBusinessAndCodeKey(admin.getBusiness(), "tc-004").orElseThrow().getId();
        List<Long> created = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 5; round++) {   // several rounds, to give the race a real chance
                MaintenanceTask task = taskService.schedule(admin, compressor.getId(), cardId,
                        taskService.today().plusDays(2).toString());
                created.add(task.getId());
                CountDownLatch start = new CountDownLatch(1);
                List<Future<String>> results = new ArrayList<>();
                for (AppUser who : List.of(admin, supervisor)) {
                    Callable<String> attempt = () -> {
                        start.await();
                        try {
                            completion.complete(who, task.getId(), "by " + who.getUsername());
                            return "ok";
                        } catch (TaskRuleException e) {
                            return "refused";
                        }
                    };
                    results.add(pool.submit(attempt));
                }
                start.countDown();
                List<String> outcome = new ArrayList<>();
                for (Future<String> f : results) {
                    outcome.add(f.get(30, TimeUnit.SECONDS));   // any other exception fails the test here
                }
                assertThat(outcome).as("round %s", round).containsExactlyInAnyOrder("ok", "refused");
                assertThat(records.countByMaintenanceTask(task)).as("round %s", round).isEqualTo(1);
                assertThat(tasks.findById(task.getId()).orElseThrow().getStatus()).isEqualTo(TaskStatus.COMPLETED);
                // Step 11: the two racing sign-offs must also produce exactly ONE next task.
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM maintenance_task WHERE generated_from_task_id = ?",
                        Long.class, task.getId())).as("round %s", round).isEqualTo(1);
                // Remove it so the next round can schedule the same card again.
                jdbc.update("DELETE FROM maintenance_task WHERE generated_from_task_id = ?", task.getId());
            }
        } finally {
            pool.shutdownNow();
            for (Long id : created) {
                jdbc.update("DELETE FROM maintenance_task WHERE generated_from_task_id = ?", id);
                jdbc.update("DELETE FROM maintenance_record WHERE maintenance_task_id = ?", id);
                jdbc.update("DELETE FROM maintenance_task WHERE id = ?", id);
            }
        }
    }
}
