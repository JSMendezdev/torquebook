package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Frequency;
import com.torquebook.domain.MaintenanceRecord;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.TaskCardRevision;
import com.torquebook.domain.TaskCardRevisionRepository;
import com.torquebook.domain.TaskCardStatus;
import com.torquebook.domain.TaskCardStep;
import com.torquebook.org.InvalidNameException;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;

/**
 * Step 12: revising, retiring and reactivating task cards, and reading earlier revisions.
 * (Creating a card is covered by TaskCardServiceTests.) Rolled back after each test.
 */
class TaskCardManageServiceTests extends TaskTestBase {

    @Autowired TaskCardRevisionRepository revisions;
    @Autowired CompletionService completion;

    private TaskCardInput content(String title, String... steps) {
        return new TaskCardInput("IGNORED-CODE", title, "Model Z", Frequency.WEEKLY, 45, "spanner", "grease",
                "Wear gloves.", List.of(steps));
    }

    private TaskCard reload(TaskCard c) {
        em.flush();
        em.clear();
        return cardService.requireFor(admin, c.getId());
    }

    private List<String> stepsOf(TaskCard c) {
        return c.getSteps().stream().map(TaskCardStep::getInstruction).toList();
    }

    // ================= revising =================

    @Test
    void revisingReplacesTheContentRaisesTheRevisionAndKeepsTheCode() {
        int before = tc001.getRevision();
        cardService.revise(admin, tc001.getId(), content("  New Title  ", " First. ", "", "Second.", "   "));
        TaskCard c = reload(tc001);
        assertThat(c.getCardCode()).isEqualTo("TC-001");                 // never changes
        assertThat(c.getTitle()).isEqualTo("New Title");
        assertThat(c.getAppliesTo()).isEqualTo("Model Z");
        assertThat(c.getFrequency()).isEqualTo(Frequency.WEEKLY);
        assertThat(c.getEstimatedMinutes()).isEqualTo(45);
        assertThat(c.getTools()).isEqualTo("spanner");
        assertThat(c.getRevision()).isEqualTo(before + 1);
        assertThat(stepsOf(c)).containsExactly("First.", "Second.");
        assertThat(c.getSteps()).extracting(TaskCardStep::getStepNumber).containsExactly(1, 2);
    }

    @Test
    void theReplacedTextIsKeptAsAnEarlierRevision() {
        TaskCard old = cardService.requireFor(admin, tc001.getId());
        String oldTitle = old.getTitle();
        List<String> oldSteps = stepsOf(old);
        String oldSafety = old.getSafety();
        long before = revisions.count();
        cardService.revise(admin, tc001.getId(), content("Second Version", "Only step."));
        cardService.revise(admin, tc001.getId(), content("Third Version", "A.", "B.", "C."));
        em.flush();
        em.clear();
        assertThat(revisions.count()).isEqualTo(before + 2);
        List<TaskCardRevision> earlier = cardService.earlierRevisions(tech, tc001.getId());
        assertThat(earlier).extracting(TaskCardRevision::getRevision).containsExactly(2, 1);   // newest first
        TaskCardRevision first = cardService.requireRevision(tech, tc001.getId(), 1);
        assertThat(first.getTitle()).isEqualTo(oldTitle);
        assertThat(first.getSteps()).isEqualTo(oldSteps);
        assertThat(first.getSafety()).isEqualTo(oldSafety);
        assertThat(first.getReplacedBy().getUsername()).isEqualTo("demo.admin");
        assertThat(first.getReplacedAt()).isNotNull();
        TaskCardRevision second = cardService.requireRevision(tech, tc001.getId(), 2);
        assertThat(second.getTitle()).isEqualTo("Second Version");
        assertThat(second.getSteps()).containsExactly("Only step.");
        assertThat(reload(tc001).getRevision()).isEqualTo(3);
    }

    @Test
    void aCardCanGrowAndShrinkItsSteps() {
        cardService.revise(admin, tc001.getId(), content("T", "1.", "2.", "3.", "4.", "5.", "6.", "7.", "8.", "9.", "10.", "11."));
        assertThat(reload(tc001).getSteps()).hasSize(11);
        cardService.revise(admin, tc001.getId(), content("T", "Only one left."));
        TaskCard c = reload(tc001);
        assertThat(stepsOf(c)).containsExactly("Only one left.");
        assertThat(cardService.requireRevision(admin, tc001.getId(), c.getRevision() - 1).getSteps()).hasSize(11);
    }

    @Test
    void savingWithoutAnyChangeMakesNoNewRevision() {
        cardService.revise(admin, tc001.getId(), content("Same", "One.", "Two."));
        int revision = reload(tc001).getRevision();
        long archived = revisions.count();
        // The same content again, with different spacing only: still "no change" after trimming.
        assertThatThrownBy(() -> cardService.revise(admin, tc001.getId(),
                new TaskCardInput("x", "  Same ", " Model Z ", Frequency.WEEKLY, 45, "spanner ", " grease",
                        "Wear gloves.", List.of("One.", "", "  Two.  "))))
                .isInstanceOf(InvalidNameException.class).hasMessage("Nothing was changed, so no new revision was made.");
        assertThat(reload(tc001).getRevision()).isEqualTo(revision);
        assertThat(revisions.count()).isEqualTo(archived);
    }

    @Test
    void reviseAppliesEveryTextRuleAndChangesNothingWhenRefused() {
        Long id = tc001.getId();
        String title = tc001.getTitle();
        long archived = revisions.count();
        assertThatThrownBy(() -> cardService.revise(admin, id, content("", "Step."))).hasMessage("Title is required.");
        assertThatThrownBy(() -> cardService.revise(admin, id, content("   ", "Step."))).hasMessage("Title is required.");
        assertThatThrownBy(() -> cardService.revise(admin, id, content("x".repeat(101), "Step.")))
                .hasMessage("Title must be 100 characters or fewer.");
        assertThatThrownBy(() -> cardService.revise(admin, id, content("T"))).hasMessage("A task card needs at least one step.");
        assertThatThrownBy(() -> cardService.revise(admin, id, content("T", "  ", "")))
                .hasMessage("A task card needs at least one step.");
        assertThatThrownBy(() -> cardService.revise(admin, id, content("T", "x".repeat(501))))
                .isInstanceOf(InvalidNameException.class);
        String[] tooMany = IntStream.rangeClosed(1, 51).mapToObj(i -> "Step " + i + ".").toArray(String[]::new);
        assertThatThrownBy(() -> cardService.revise(admin, id, content("T", tooMany)))
                .hasMessage("A task card can have at most 50 steps.");
        assertThatThrownBy(() -> cardService.revise(admin, id,
                new TaskCardInput("x", "T", null, null, 30, null, null, null, List.of("Step."))))
                .hasMessage("Frequency is required.");
        assertThatThrownBy(() -> cardService.revise(admin, id,
                new TaskCardInput("x", "T", null, Frequency.WEEKLY, 0, null, null, null, List.of("Step."))))
                .hasMessageStartingWith("Estimated time must be between");
        assertThatThrownBy(() -> cardService.revise(admin, id,
                new TaskCardInput("x", "T", null, Frequency.WEEKLY, 30, "x".repeat(1001), null, null, List.of("Step."))))
                .isInstanceOf(InvalidNameException.class);
        TaskCard c = reload(tc001);
        assertThat(c.getTitle()).isEqualTo(title);
        assertThat(c.getRevision()).isEqualTo(1);
        assertThat(revisions.count()).isEqualTo(archived);
    }

    @Test
    void fiftyStepsOfFiveHundredCharactersFitInTheArchive() {
        String[] big = IntStream.rangeClosed(1, 50).mapToObj(i -> "x".repeat(500)).toArray(String[]::new);
        cardService.revise(admin, tc001.getId(), content("Big", big));
        cardService.revise(admin, tc001.getId(), content("Small again", "One."));
        em.flush();
        em.clear();
        assertThat(cardService.requireRevision(admin, tc001.getId(), 2).getSteps()).hasSize(50).allMatch(s -> s.length() == 500);
    }

    @Test
    void titlesMayRepeatAcrossCards() {
        cardService.revise(admin, tc002.getId(), content(tc001.getTitle(), "Step."));
        assertThat(reload(tc002).getTitle()).isEqualTo(tc001.getTitle());
    }

    // ================= who, and which business =================

    @Test
    void onlyTheAdministratorMayReviseRetireOrReactivate() {
        for (AppUser u : new AppUser[] {manager, supervisor, tech}) {
            String who = u.getUsername();
            assertThatThrownBy(() -> cardService.revise(u, tc001.getId(), content("Hacked", "Step.")))
                    .as(who).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> cardService.retire(u, tc001.getId())).as(who).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> cardService.reactivate(u, tc001.getId())).as(who).isInstanceOf(AccessDeniedException.class);
            assertThat(cardService.mayManage(u)).as(who).isFalse();
        }
        assertThat(cardService.mayManage(admin)).isTrue();
        TaskCard c = reload(tc001);
        assertThat(c.getRevision()).isEqualTo(1);
        assertThat(c.isActive()).isTrue();
    }

    @Test
    void anotherBusinessesCardIsNotFoundForEveryAction() {
        Long foreign = foreignCard.getId();
        assertThatThrownBy(() -> cardService.revise(admin, foreign, content("Hacked", "Step.")))
                .isInstanceOf(TaskCardNotFoundException.class);
        assertThatThrownBy(() -> cardService.retire(admin, foreign)).isInstanceOf(TaskCardNotFoundException.class);
        assertThatThrownBy(() -> cardService.reactivate(admin, foreign)).isInstanceOf(TaskCardNotFoundException.class);
        assertThatThrownBy(() -> cardService.earlierRevisions(admin, foreign)).isInstanceOf(TaskCardNotFoundException.class);
        assertThatThrownBy(() -> cardService.requireRevision(admin, foreign, 1)).isInstanceOf(TaskCardNotFoundException.class);
        assertThatThrownBy(() -> cardService.revise(admin, 999_999_999L, content("x", "Step.")))
                .isInstanceOf(TaskCardNotFoundException.class);
        // Its earlier revisions are also out of reach once it has some.
        cardService.revise(foreignAdmin, foreign, content("Foreign v2", "Step."));
        assertThatThrownBy(() -> cardService.requireRevision(admin, foreign, 1)).isInstanceOf(TaskCardNotFoundException.class);
        assertThat(cardService.requireRevision(foreignAdmin, foreign, 1).getTitle()).isEqualTo("Foreign Procedure");
        assertThatThrownBy(() -> cardService.requireRevision(foreignAdmin, tc001.getId(), 1))
                .isInstanceOf(TaskCardNotFoundException.class);
    }

    @Test
    void aRevisionNumberThatWasNeverReplacedIsNotFound() {
        assertThat(cardService.earlierRevisions(admin, tc001.getId())).isEmpty();
        assertThatThrownBy(() -> cardService.requireRevision(admin, tc001.getId(), 1)).isInstanceOf(TaskCardNotFoundException.class);
        cardService.revise(admin, tc001.getId(), content("v2", "Step."));
        assertThatThrownBy(() -> cardService.requireRevision(admin, tc001.getId(), 2)).isInstanceOf(TaskCardNotFoundException.class);
        assertThatThrownBy(() -> cardService.requireRevision(admin, tc001.getId(), 0)).isInstanceOf(TaskCardNotFoundException.class);
        assertThatThrownBy(() -> cardService.requireRevision(admin, tc001.getId(), 99)).isInstanceOf(TaskCardNotFoundException.class);
    }

    // ================= records and tasks =================

    @Test
    void aRecordKeepsTheRevisionItWasDoneUnderAndThatTextStaysReadable() {
        MaintenanceTask t = scheduled(compressor, tc001, 1);
        String oldTitle = tc001.getTitle();
        MaintenanceRecord r = completion.complete(supervisor, t.getId(), null);
        cardService.revise(admin, tc001.getId(), content("Rewritten Procedure", "New step."));
        em.flush();
        em.clear();
        assertThat(r.getCardRevision()).isEqualTo(1);
        assertThat(r.getCardTitle()).isEqualTo(oldTitle);
        assertThat(cardService.requireRevision(supervisor, tc001.getId(), r.getCardRevision()).getTitle()).isEqualTo(oldTitle);
        // The next task (Step 11) is done under the new revision, with the new weekly interval.
        MaintenanceTask next = tasks.findByGeneratedFromAndBusiness(t, demo).orElseThrow();
        MaintenanceRecord r2 = completion.complete(supervisor, next.getId(), null);
        assertThat(r2.getCardRevision()).isEqualTo(2);
        assertThat(r2.getCardTitle()).isEqualTo("Rewritten Procedure");
        em.flush();
        em.clear();
        assertThat(tasks.findByGeneratedFromAndBusiness(next, demo).orElseThrow().getDueDate()).isEqualTo(today.plusWeeks(1));
    }

    @Test
    void aRetiredCardCannotBeScheduledButItsOpenTasksCanStillBeCompleted() {
        MaintenanceTask open = scheduled(compressor, tc001, 1);
        assertThat(cardService.retire(admin, tc001.getId()).getStatus()).isEqualTo(TaskCardStatus.RETIRED);
        em.flush();
        em.clear();
        assertThat(cardService.activeOptionsFor(admin)).extracting(o -> o.id()).doesNotContain(tc001.getId());
        assertThatThrownBy(() -> scheduled(pump, tc001, 3)).isInstanceOf(TaskRuleException.class)
                .hasMessage("Choose a task card from the list.");
        completion.complete(supervisor, open.getId(), null);
        em.flush();
        em.clear();
        assertThat(tasks.findByGeneratedFromAndBusiness(open, demo)).isEmpty();   // no next task for a retired card
        // Reading it, and its list entry, still work.
        assertThat(cardService.requireFor(tech, tc001.getId()).isActive()).isFalse();

        assertThat(cardService.reactivate(admin, tc001.getId()).isActive()).isTrue();
        assertThat(scheduled(pump, tc001, 3).isOpen()).isTrue();
    }

    @Test
    void aRetiredCardCanStillBeRevised() {
        cardService.retire(admin, tc001.getId());
        cardService.revise(admin, tc001.getId(), content("Fixed while retired", "Step."));
        TaskCard c = reload(tc001);
        assertThat(c.getRevision()).isEqualTo(2);
        assertThat(c.isActive()).isFalse();
    }

    @Test
    void aLineBreakInsideAStepBecomesASpaceSoTheArchiveStillSplitsCorrectly() {
        cardService.revise(admin, tc001.getId(), content("Two steps", "Open the valve\nslowly.", "Close\r\nit\u2028again."));
        cardService.revise(admin, tc001.getId(), content("Next", "Other."));
        em.flush();
        em.clear();
        assertThat(cardService.requireRevision(admin, tc001.getId(), 2).getSteps())
                .containsExactly("Open the valve slowly.", "Close  it again.");
    }
}
