package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Frequency;
import com.torquebook.domain.Role;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.TaskCardStatus;
import com.torquebook.domain.TaskCardStep;
import com.torquebook.org.DuplicateNameException;
import com.torquebook.org.InvalidNameException;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;

/** Part 5A: the task card rules in the service. Rolled back after each test. */
@SpringBootTest
@Transactional
class TaskCardServiceTests {

    @Autowired TaskCardService service;
    @Autowired BusinessRepository businesses;
    @Autowired AppUserRepository users;

    AppUser adminA, adminB;

    @BeforeEach
    void setUp() {
        Business a = businesses.save(new Business("Card Test A"));
        Business b = businesses.save(new Business("Card Test B"));
        adminA = users.save(new AppUser(a, "card.admin.a", "h", "Admin A", Role.ADMINISTRATOR));
        adminB = users.save(new AppUser(b, "card.admin.b", "h", "Admin B", Role.ADMINISTRATOR));
    }

    private static TaskCardInput card(String code, String title) {
        return new TaskCardInput(code, title, null, Frequency.MONTHLY, 30, null, null, null, List.of("Do it."));
    }

    private static TaskCardInput with(int minutes, Frequency f, String tools, String... steps) {
        return new TaskCardInput("X-1", "Title", null, f, minutes, tools, null, null, Arrays.asList(steps));
    }

    // ---- code and title ----
    @Test
    void trimsCodeTitleAndOptionalText() {
        TaskCard c = service.create(adminA, new TaskCardInput("  TC-9 ", "  Title  ", "  Model X ",
                Frequency.WEEKLY, 15, " wrench ", "   ", " ", List.of("  Step one.  ")));
        assertThat(c.getCardCode()).isEqualTo("TC-9");
        assertThat(c.getTitle()).isEqualTo("Title");
        assertThat(c.getAppliesTo()).isEqualTo("Model X");
        assertThat(c.getTools()).isEqualTo("wrench");
        assertThat(c.getMaterials()).isNull();
        assertThat(c.getSafety()).isNull();
        assertThat(c.getSteps()).extracting(TaskCardStep::getInstruction).containsExactly("Step one.");
        assertThat(c.getRevision()).isEqualTo(1);
        assertThat(c.getStatus()).isEqualTo(TaskCardStatus.ACTIVE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t", " "})
    void rejectsEmptyOrWhitespaceCodeAndTitle(String blank) {
        assertThatThrownBy(() -> service.create(adminA, card(blank, "Title")))
                .isInstanceOf(InvalidNameException.class).hasMessage("Card code is required.");
        assertThatThrownBy(() -> service.create(adminA, card("X-1", blank)))
                .isInstanceOf(InvalidNameException.class).hasMessage("Title is required.");
    }

    @Test
    void rejectsNullCodeAndTitle() {
        assertThatThrownBy(() -> service.create(adminA, card(null, "Title"))).isInstanceOf(InvalidNameException.class);
        assertThatThrownBy(() -> service.create(adminA, card("X-1", null))).isInstanceOf(InvalidNameException.class);
    }

    @Test
    void codeAndTitleAllow100CharactersAndReject101() {
        assertThat(service.create(adminA, card("c".repeat(100), "t".repeat(100))).getTitle()).hasSize(100);
        assertThatThrownBy(() -> service.create(adminA, card("c".repeat(101), "T")))
                .hasMessage("Card code must be 100 characters or fewer.");
        assertThatThrownBy(() -> service.create(adminA, card("X-2", "t".repeat(101))))
                .hasMessage("Title must be 100 characters or fewer.");
    }

    @Test
    void codeIsUniquePerBusinessIgnoringCaseAndSpaces() {
        service.create(adminA, card("TC-9", "First"));
        assertThatThrownBy(() -> service.create(adminA, card("TC-9", "Second"))).isInstanceOf(DuplicateNameException.class);
        assertThatThrownBy(() -> service.create(adminA, card("tc-9", "Second"))).isInstanceOf(DuplicateNameException.class);
        assertThatThrownBy(() -> service.create(adminA, card("  Tc-9 ", "Second"))).isInstanceOf(DuplicateNameException.class);
    }

    @Test
    void sameCodeIsAllowedInAnotherBusinessAndTitlesMayRepeat() {
        service.create(adminA, card("TC-9", "Same Title"));
        assertThat(service.create(adminB, card("TC-9", "Same Title")).getCardCode()).isEqualTo("TC-9");
        assertThat(service.create(adminA, card("TC-10", "Same Title")).getTitle()).isEqualTo("Same Title");
    }

    // ---- minutes, frequency, long text ----
    @ParameterizedTest
    @ValueSource(ints = {0, -5, 1441, Integer.MAX_VALUE})
    void rejectsMinutesOutsideOneToOneDay(int minutes) {
        assertThatThrownBy(() -> service.create(adminA, with(minutes, Frequency.WEEKLY, null, "Step")))
                .isInstanceOf(InvalidNameException.class).hasMessage("Estimated time must be between 1 and 1440 minutes.");
    }

    @Test
    void acceptsOneMinuteAndOneDay() {
        assertThat(service.create(adminA, with(1, Frequency.WEEKLY, null, "Step")).getEstimatedMinutes()).isEqualTo(1);
        assertThat(service.create(adminA, new TaskCardInput("X-2", "T", null, Frequency.ANNUAL, 1440, null, null, null,
                List.of("Step"))).getEstimatedMinutes()).isEqualTo(1440);
    }

    @Test
    void frequencyIsRequired() {
        assertThatThrownBy(() -> service.create(adminA, with(30, null, null, "Step")))
                .isInstanceOf(InvalidNameException.class).hasMessage("Frequency is required.");
    }

    @Test
    void toolsMaterialsAndSafetyAllow1000CharactersAndReject1001() {
        assertThat(service.create(adminA, with(30, Frequency.WEEKLY, "x".repeat(1000), "Step")).getTools()).hasSize(1000);
        assertThatThrownBy(() -> service.create(adminA, new TaskCardInput("X-2", "T", null, Frequency.WEEKLY, 30,
                "x".repeat(1001), null, null, List.of("Step")))).hasMessage("Tools must be 1000 characters or fewer.");
        assertThatThrownBy(() -> service.create(adminA, new TaskCardInput("X-3", "T", null, Frequency.WEEKLY, 30,
                null, "x".repeat(1001), null, List.of("Step")))).hasMessage("Materials must be 1000 characters or fewer.");
        assertThatThrownBy(() -> service.create(adminA, new TaskCardInput("X-4", "T", null, Frequency.WEEKLY, 30,
                null, null, "x".repeat(1001), List.of("Step")))).hasMessage("Safety must be 1000 characters or fewer.");
        assertThatThrownBy(() -> service.create(adminA, new TaskCardInput("X-5", "T", "x".repeat(101), Frequency.WEEKLY, 30,
                null, null, null, List.of("Step")))).hasMessage("Applies to must be 100 characters or fewer.");
    }

    // ---- steps ----
    @Test
    void stepsAreNumberedFromOneInOrderAndBlankLinesAreDropped() {
        TaskCard c = service.create(adminA, with(30, Frequency.WEEKLY, null, " First ", "", "   ", "Second", null, "Third"));
        assertThat(c.getSteps()).extracting(TaskCardStep::getStepNumber).containsExactly(1, 2, 3);
        assertThat(c.getSteps()).extracting(TaskCardStep::getInstruction).containsExactly("First", "Second", "Third");
    }

    @Test
    void aCardNeedsAtLeastOneStep() {
        assertThatThrownBy(() -> service.create(adminA, with(30, Frequency.WEEKLY, null)))
                .isInstanceOf(InvalidNameException.class).hasMessage("A task card needs at least one step.");
        assertThatThrownBy(() -> service.create(adminA, with(30, Frequency.WEEKLY, null, "  ", "")))
                .isInstanceOf(InvalidNameException.class);
        assertThatThrownBy(() -> service.create(adminA, new TaskCardInput("X-1", "T", null, Frequency.WEEKLY, 30,
                null, null, null, null))).isInstanceOf(InvalidNameException.class);
    }

    @Test
    void aStepAllows500CharactersAndRejects501() {
        assertThat(service.create(adminA, with(30, Frequency.WEEKLY, null, "s".repeat(500))).getSteps()).hasSize(1);
        assertThatThrownBy(() -> service.create(adminA, new TaskCardInput("X-2", "T", null, Frequency.WEEKLY, 30,
                null, null, null, List.of("ok", "s".repeat(501)))))
                .isInstanceOf(InvalidNameException.class).hasMessage("Step 2 must be 500 characters or fewer.");
    }

    // ---- who may create, and who may read ----
    @Test
    void onlyTheAdministratorMayCreateCards() {
        Business biz = adminA.getBusiness();
        for (Role role : new Role[] {Role.DEPARTMENT_MANAGER, Role.WORK_CENTER_SUPERVISOR, Role.TECHNICIAN}) {
            AppUser caller = new AppUser(biz, "u", "h", "U", role);
            assertThatThrownBy(() -> service.create(caller, card("X-1", "T")))
                    .as("role %s", role).isInstanceOf(AccessDeniedException.class);
        }
    }

    @Test
    void everyRoleReadsCardsOfOwnBusinessAndNeverAnotherBusinesss() {
        TaskCard mine = service.create(adminA, card("A-1", "Mine"));
        TaskCard theirs = service.create(adminB, card("B-1", "Theirs"));
        for (Role role : Role.values()) {
            AppUser reader = new AppUser(adminA.getBusiness(), "r", "h", "R", role);
            assertThat(service.listFor(reader, "", 0).getContent()).extracting(TaskCard::getCardCode).containsExactly("A-1");
            assertThat(service.requireFor(reader, mine.getId()).getSteps()).hasSize(1);
            assertThatThrownBy(() -> service.requireFor(reader, theirs.getId()))
                    .as("role %s", role).isInstanceOf(TaskCardNotFoundException.class);
        }
        assertThatThrownBy(() -> service.requireFor(adminA, 999_999_999L)).isInstanceOf(TaskCardNotFoundException.class);
        assertThatThrownBy(() -> service.requireFor(adminA, null)).isInstanceOf(TaskCardNotFoundException.class);
    }

    @Test
    void listIsSearchedByCodeOrTitleAndPaged() {
        for (int i = 1; i <= 30; i++) {
            service.create(adminA, card(String.format("PG-%02d", i), "Paging Card " + i));
        }
        service.create(adminA, card("ZZ-1", "100% Check"));
        assertThat(service.listFor(adminA, "", 0).getContent()).hasSize(25);
        assertThat(service.listFor(adminA, "", 0).getTotalElements()).isEqualTo(31);
        assertThat(service.listFor(adminA, "", 1).getContent()).hasSize(6);
        assertThat(service.listFor(adminA, "pg-0", 0).getTotalElements()).isEqualTo(9);
        assertThat(service.listFor(adminA, "PAGING CARD 30", 0).getContent()).extracting(TaskCard::getCardCode).containsExactly("PG-30");
        assertThat(service.listFor(adminA, "%", 0).getContent()).extracting(TaskCard::getCardCode).containsExactly("ZZ-1");
        assertThat(service.listFor(adminB, "", 0).getContent()).isEmpty();
    }
}
