package com.torquebook.history;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.MaintenanceRecord;
import com.torquebook.domain.MaintenanceRecordRepository;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.Role;
import com.torquebook.domain.TaskCard;
import com.torquebook.equipment.EquipmentInput;
import com.torquebook.org.Paging;
import com.torquebook.tasks.CompletionService;
import com.torquebook.tasks.TaskTestBase;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;

/**
 * Part 8A: who sees which completion records, and how search, dates and paging narrow them.
 *
 * Records (oldest first), each with its own completion time:
 *   rA1 compressor (Bay A), done by tech        rA2 compressor (Bay A), done by the supervisor
 *   rB1 pump (Bay B), done by techB             rF1 generator (Building Systems), done by the admin
 *   rX  another business's lathe, done by that business's admin
 */
class HistoryServiceTests extends TaskTestBase {

    @Autowired HistoryService history;
    @Autowired CompletionService completion;
    @Autowired MaintenanceRecordRepository records;
    @Autowired Clock clock;

    AppUser techB;
    MaintenanceRecord rA1, rA2, rB1, rF1, rX;
    Instant base;

    @BeforeEach
    void someHistory() {
        techB = users.save(new AppUser(demo, "tech.b", "h", "Blake BayB", Role.TECHNICIAN, bayB.getDepartment(), bayB));
        base = Instant.parse("2026-10-01T15:00:00Z");
        rA1 = recordAt(compressor, tc001, tech, base);
        rA2 = recordAt(compressor, tc001, supervisor, base.plusSeconds(3600));
        rB1 = recordAt(pump, tc004, techB, base.plusSeconds(7200));
        rF1 = recordAt(generator, tc002, admin, base.plusSeconds(10800));
        rX = recordAt(foreignLathe, foreignCard, foreignAdmin, base.plusSeconds(14400));
    }

    /**
     * A completed task with a record at a chosen moment, written straight to the database so
     * the test controls the time. (CompletionService always uses "now".)
     */
    private MaintenanceRecord recordAt(Equipment machine, TaskCard card, AppUser by, Instant at) {
        MaintenanceTask t = tasks.saveAndFlush(new MaintenanceTask(machine, card, today, by, at));
        MaintenanceRecord r = records.saveAndFlush(new MaintenanceRecord(t, by, at, "note " + machine.getEquipmentCode()));
        t.complete();
        tasks.saveAndFlush(t);
        return r;
    }

    private List<Long> ids(AppUser u) {
        return ids(history.listVisibleTo(u, "", "", "", 0));
    }

    private List<Long> ids(AppUser u, String q) {
        return ids(history.listVisibleTo(u, q, "", "", 0));
    }

    private static List<Long> ids(Page<MaintenanceRecord> page) {
        return page.getContent().stream().map(MaintenanceRecord::getId).toList();
    }

    private static List<Long> of(MaintenanceRecord... rs) {
        return java.util.Arrays.stream(rs).map(MaintenanceRecord::getId).toList();
    }

    private void cannotOpen(AppUser u, MaintenanceRecord... rs) {
        for (MaintenanceRecord r : rs) {
            assertThatThrownBy(() -> history.requireVisibleTo(u, r.getId()))
                    .as("%s opening record %s", u.getUsername(), r.getId())
                    .isInstanceOf(HistoryNotFoundException.class);
        }
    }

    private void canOpen(AppUser u, MaintenanceRecord... rs) {
        for (MaintenanceRecord r : rs) {
            assertThat(history.requireVisibleTo(u, r.getId()).getId()).isEqualTo(r.getId());
        }
    }

    // ================= scope per role =================

    @Test
    void administratorSeesEveryRecordOfOwnBusinessNewestFirst() {
        assertThat(ids(admin)).isEqualTo(of(rF1, rB1, rA2, rA1));
        canOpen(admin, rA1, rA2, rB1, rF1);
        cannotOpen(admin, rX);
        assertThat(ids(foreignAdmin)).isEqualTo(of(rX));
        cannotOpen(foreignAdmin, rA1, rF1);
    }

    @Test
    void departmentManagerSeesOwnDepartmentOnly() {
        assertThat(ids(manager)).isEqualTo(of(rB1, rA2, rA1));
        canOpen(manager, rA1, rB1);
        cannotOpen(manager, rF1, rX);
    }

    @Test
    void supervisorSeesOwnWorkCenterWhoeverDidTheWork() {
        assertThat(ids(supervisor)).isEqualTo(of(rA2, rA1));
        canOpen(supervisor, rA1, rA2);
        cannotOpen(supervisor, rB1, rF1, rX);
    }

    @Test
    void technicianSeesOnlyWorkTheyCompleted() {
        assertThat(ids(tech)).isEqualTo(of(rA1));          // not rA2: same machine, done by the supervisor
        canOpen(tech, rA1);
        cannotOpen(tech, rA2, rB1, rF1, rX);
        assertThat(ids(techB)).isEqualTo(of(rB1));
        cannotOpen(techB, rA1);
    }

    @Test
    void aTechnicianDoesNotSeeATaskOfTheirsThatSomeoneElseCompleted() {
        MaintenanceTask t = scheduled(lift(), tc003, 2);
        taskService.assign(admin, t.getId(), tech.getId());
        MaintenanceRecord bySupervisor = completion.complete(supervisor, t.getId(), null);
        assertThat(ids(tech)).doesNotContain(bySupervisor.getId());
        cannotOpen(tech, bySupervisor);
        canOpen(supervisor, bySupervisor);
    }

    @Test
    void usersWithoutTheAssignmentTheirRoleNeedsSeeNothing() {
        AppUser lostManager = users.save(new AppUser(demo, "lost.manager", "h", "Lost", Role.DEPARTMENT_MANAGER));
        AppUser lostSupervisor = users.save(new AppUser(demo, "lost.sup", "h", "Lost", Role.WORK_CENTER_SUPERVISOR,
                bayA.getDepartment(), null));
        for (AppUser u : List.of(lostManager, lostSupervisor)) {
            assertThat(ids(u)).as(u.getUsername()).isEmpty();
            cannotOpen(u, rA1, rB1, rF1);
        }
    }

    @Test
    void unknownAndMissingIdsAreNotFound() {
        assertThatThrownBy(() -> history.requireVisibleTo(admin, 999_999_999L)).isInstanceOf(HistoryNotFoundException.class);
        assertThatThrownBy(() -> history.requireVisibleTo(admin, null)).isInstanceOf(HistoryNotFoundException.class);
    }

    // ================= records stay where the work was done =================

    @Test
    void afterAMoveTheNewWorkCentersSupervisorDoesNotSeeOldRecords() {
        AppUser supB = users.save(new AppUser(demo, "sup.b", "h", "Sup BayB", Role.WORK_CENTER_SUPERVISOR,
                bayB.getDepartment(), bayB));
        AppUser supF = users.save(new AppUser(demo, "sup.f", "h", "Sup Facilities", Role.WORK_CENTER_SUPERVISOR,
                building.getDepartment(), building));
        AppUser managerF = users.save(new AppUser(demo, "mgr.f", "h", "Mgr Facilities", Role.DEPARTMENT_MANAGER,
                building.getDepartment(), null));
        // The compressor moves from Bay A (Shop Floor) to Building Systems (Facilities).
        service.update(admin, compressor.getId(), building.getId(),
                new EquipmentInput(compressor.getName(), compressor.getEquipmentCode(), null, null, null), "ACTIVE");
        em.flush();
        em.clear();
        assertThat(ids(supervisor)).isEqualTo(of(rA2, rA1));     // the old work center keeps its records
        assertThat(ids(manager)).contains(rA1.getId(), rA2.getId());   // and so does the old department's manager
        assertThat(ids(admin)).contains(rA1.getId(), rA2.getId());
        assertThat(ids(supF)).doesNotContain(rA1.getId(), rA2.getId());   // the new work center does not get them
        assertThat(ids(managerF)).doesNotContain(rA1.getId(), rA2.getId());
        cannotOpen(supF, rA1, rA2);
        cannotOpen(managerF, rA1);
        assertThat(ids(supB)).isEqualTo(of(rB1));
    }

    @Test
    void aRecordKeepsTheMachineAndCardAsTheyWereOnTheDay() {
        String oldTitle = tc001.getTitle();
        // The machine is renamed and given a new code; the card is revised.
        service.update(admin, compressor.getId(), bayA.getId(),
                new EquipmentInput("Renamed Compressor", "EQ-001-NEW", null, null, null), "ACTIVE");
        em.flush();
        em.createNativeQuery("UPDATE task_card SET title = 'Rewritten', revision = revision + 1 WHERE id = :id")
                .setParameter("id", tc001.getId()).executeUpdate();
        em.clear();
        MaintenanceRecord r = history.requireVisibleTo(admin, rA1.getId());
        assertThat(r.getEquipmentCode()).isEqualTo("EQ-001");
        assertThat(r.getEquipmentName()).isEqualTo("Shop Air Compressor");
        assertThat(r.getCardTitle()).isEqualTo(oldTitle);
        assertThat(r.getCardRevision()).isEqualTo(tc001.getRevision());
        // Search finds the record by what was recorded, not by the new name.
        assertThat(ids(admin, "EQ-001-NEW")).isEmpty();
        assertThat(ids(admin, "renamed")).isEmpty();
        assertThat(ids(admin, "shop air")).isEqualTo(of(rA2, rA1));
    }

    @Test
    void historyOfARetiredMachineStaysReadable() {
        service.retire(admin, compressor.getId());
        em.flush();
        em.clear();
        assertThat(ids(admin)).contains(rA1.getId(), rA2.getId());
        canOpen(supervisor, rA1);
        canOpen(tech, rA1);
    }

    // ================= search =================

    @Test
    void searchMatchesMachineCodeOrNameOrCardCodeIgnoringCase() {
        assertThat(ids(admin, "eq-004")).isEqualTo(of(rB1));
        assertThat(ids(admin, "HYDRAULIC")).isEqualTo(of(rB1));
        assertThat(ids(admin, "tc-002")).isEqualTo(of(rF1));
        assertThat(ids(admin, "  tc-001  ")).isEqualTo(of(rA2, rA1));
        assertThat(ids(admin, "no such thing")).isEmpty();
    }

    @Test
    void searchNeverWidensTheScope() {
        assertThat(ids(supervisor, "eq-004")).isEmpty();
        assertThat(ids(supervisor, "generator")).isEmpty();
        assertThat(ids(tech, "tc-001")).isEqualTo(of(rA1));
        assertThat(ids(manager, "fx-001")).isEmpty();
        assertThat(ids(admin, "foreign")).isEmpty();
        assertThat(ids(admin, "FX-001")).isEmpty();
    }

    @Test
    void percentAndUnderscoreAreOrdinaryText() {
        assertThat(ids(admin, "%")).isEmpty();
        assertThat(ids(admin, "_")).isEmpty();
        assertThat(ids(admin, "eq_00")).isEmpty();
        Equipment odd = add(bayA, "Odd 100% Press", "OD_1");
        MaintenanceRecord rOdd = recordAt(odd, tc002, admin, base.plusSeconds(20000));
        assertThat(ids(admin, "100%")).isEqualTo(of(rOdd));
        assertThat(ids(admin, "od_1")).isEqualTo(of(rOdd));
    }

    @Test
    void overlongSearchIsCutTo100Characters() {
        assertThat(history.listVisibleTo(admin, "x".repeat(500), "", "", 0).getContent()).isEmpty();
        assertThat(HistoryService.cleanFilter("x".repeat(500), "", "").q()).hasSize(100);
    }

    // ================= dates =================

    @Test
    void bothDatesAreIncludedAndReadInTheInstallationsTimeZone() {
        ZoneId zone = clock.getZone();
        LocalDate day = LocalDate.of(2026, 9, 10);
        Instant dayStart = day.atStartOfDay(zone).toInstant();
        Instant nextStart = day.plusDays(1).atStartOfDay(zone).toInstant();
        MaintenanceRecord justBefore = recordAt(lift(), tc001, admin, dayStart.minusSeconds(1));
        MaintenanceRecord atStart = recordAt(lift(), tc002, admin, dayStart);
        MaintenanceRecord atEnd = recordAt(lift(), tc003, admin, nextStart.minusSeconds(1));
        MaintenanceRecord nextDay = recordAt(lift(), tc004, admin, nextStart);
        String d = day.toString();
        assertThat(ids(history.listVisibleTo(admin, "", d, d, 0))).isEqualTo(of(atEnd, atStart));
        assertThat(ids(history.listVisibleTo(admin, "lf-1", d, "", 0))).isEqualTo(of(nextDay, atEnd, atStart));
        assertThat(ids(history.listVisibleTo(admin, "lf-1", "", d, 0))).isEqualTo(of(atEnd, atStart, justBefore));
        assertThat(ids(history.listVisibleTo(admin, "", "2026-10-01", "2026-10-01", 0))).isEqualTo(of(rF1, rB1, rA2, rA1));
    }

    @Test
    void datesNarrowButNeverWidenTheScope() {
        assertThat(ids(history.listVisibleTo(supervisor, "", "2000-01-01", "2999-12-31", 0))).isEqualTo(of(rA2, rA1));
        assertThat(ids(history.listVisibleTo(tech, "", "2026-01-01", "", 0))).isEqualTo(of(rA1));
    }

    @Test
    void badDatesGiveAClearMessage() {
        assertThatThrownBy(() -> history.listVisibleTo(admin, "", "2026-13-01", "", 0))
                .isInstanceOf(HistoryFilterException.class).hasMessage("Enter the From date as a real date.");
        assertThatThrownBy(() -> history.listVisibleTo(admin, "", "", "yesterday", 0))
                .isInstanceOf(HistoryFilterException.class).hasMessage("Enter the To date as a real date.");
        assertThatThrownBy(() -> history.listVisibleTo(admin, "", "2026-10-02", "2026-10-01", 0))
                .isInstanceOf(HistoryFilterException.class).hasMessage("The From date must be on or before the To date.");
        assertThatThrownBy(() -> history.listVisibleTo(admin, "", "1999-12-31", "", 0))
                .isInstanceOf(HistoryFilterException.class).hasMessageContaining("2000");
        assertThat(ids(history.listVisibleTo(admin, "", "  2026-10-01  ", "   ", 0))).hasSize(4);   // trimmed; blank = no limit
    }

    @Test
    void theFilterShownBackOnlyKeepsCleanDates() {
        HistoryService.Filter f = HistoryService.cleanFilter("  pump ", " 2026-10-01 ", "<script>");
        assertThat(f.q()).isEqualTo("pump");
        assertThat(f.from()).isEqualTo("2026-10-01");
        assertThat(f.to()).isEmpty();
    }

    // ================= paging =================

    @Test
    void historyComesBackOnePageAtATimeNewestFirst() {
        Equipment lift = lift();
        for (int i = 1; i <= 30; i++) {
            recordAt(lift, tc001, supervisor, base.minusSeconds(86_400L * i));   // 30 older records
        }
        Page<MaintenanceRecord> first = history.listVisibleTo(supervisor, "", "", "", 0);
        Page<MaintenanceRecord> second = history.listVisibleTo(supervisor, "", "", "", 1);
        assertThat(first.getTotalElements()).isEqualTo(32);
        assertThat(first.getContent()).hasSize(Paging.PAGE_SIZE);
        assertThat(second.getContent()).hasSize(7);
        assertThat(first.getContent().get(0).getId()).isEqualTo(rA2.getId());
        assertThat(first.getContent()).isSortedAccordingTo((a, b) -> b.getCompletedAt().compareTo(a.getCompletedAt()));
        assertThat(ids(first)).doesNotContainAnyElementsOf(ids(second));
        assertThat(history.listVisibleTo(supervisor, "", "", "", -5).getNumber()).isZero();
        assertThat(history.listVisibleTo(supervisor, "", "", "", 99).getContent()).isEmpty();
    }

    private Equipment liftCache;

    private Equipment lift() {
        if (liftCache == null) liftCache = add(bayA, "Vehicle Lift", "LF-1");
        return liftCache;
    }
}
