package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Frequency;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.TaskCardRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Goes around TaskCardService and writes straight to the database, to prove the DATABASE
 * rejects bad task cards even if the application code is bypassed.
 */
@SpringBootTest
@Transactional
class TaskCardDatabaseConstraintTests {

    @Autowired BusinessRepository businesses;
    @Autowired TaskCardRepository cards;
    @Autowired JdbcTemplate jdbc;

    Business a, b;

    @BeforeEach
    void setUp() {
        a = businesses.save(new Business("Card DB A"));
        b = businesses.save(new Business("Card DB B"));
    }

    private TaskCard save(Business biz, String code, String title, String appliesTo, Frequency f,
                          int minutes, String tools, String... steps) {
        TaskCard c = new TaskCard(biz, code, title, appliesTo, f, minutes, tools, null, null);
        for (String s : steps) c.addStep(s);
        return cards.saveAndFlush(c);
    }

    private TaskCard ok(Business biz, String code) {
        return save(biz, code, "Title", null, Frequency.MONTHLY, 30, null, "Step one.");
    }

    private void expectRejected(Runnable write) {
        assertThatThrownBy(write::run).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test void validCardIsAccepted() { assertThat(ok(a, "C-1").getId()).isNotNull(); }
    @Test void nullCodeRejected() { expectRejected(() -> ok(a, null)); }
    @Test void emptyCodeRejected() { expectRejected(() -> ok(a, "")); }
    @Test void whitespaceCodeRejected() { expectRejected(() -> ok(a, "   ")); }
    @Test void untrimmedCodeRejected() { expectRejected(() -> ok(a, " C-1 ")); }
    @Test void code101CharactersRejected() { expectRejected(() -> ok(a, "c".repeat(101))); }
    @Test void duplicateCodeRejected() { ok(a, "C-1"); expectRejected(() -> ok(a, "C-1")); }
    @Test void duplicateCodeDifferentCaseRejected() { ok(a, "C-1"); expectRejected(() -> ok(a, "c-1")); }
    @Test void sameCodeOtherBusinessAccepted() { ok(a, "C-1"); ok(b, "C-1"); }

    @Test void nullTitleRejected() { expectRejected(() -> save(a, "C-1", null, null, Frequency.WEEKLY, 30, null, "S")); }
    @Test void blankTitleRejected() { expectRejected(() -> save(a, "C-1", "  ", null, Frequency.WEEKLY, 30, null, "S")); }
    @Test void title101CharactersRejected() { expectRejected(() -> save(a, "C-1", "t".repeat(101), null, Frequency.WEEKLY, 30, null, "S")); }
    @Test void untrimmedAppliesToRejected() { expectRejected(() -> save(a, "C-1", "T", " x ", Frequency.WEEKLY, 30, null, "S")); }
    @Test void nullFrequencyRejected() { expectRejected(() -> save(a, "C-1", "T", null, null, 30, null, "S")); }
    @Test void zeroMinutesRejected() { expectRejected(() -> save(a, "C-1", "T", null, Frequency.WEEKLY, 0, null, "S")); }
    @Test void moreThanOneDayOfMinutesRejected() { expectRejected(() -> save(a, "C-1", "T", null, Frequency.WEEKLY, 1441, null, "S")); }
    @Test void tools1001CharactersRejected() { expectRejected(() -> save(a, "C-1", "T", null, Frequency.WEEKLY, 30, "x".repeat(1001), "S")); }

    @Test void blankStepRejected() { expectRejected(() -> save(a, "C-1", "T", null, Frequency.WEEKLY, 30, null, "  ")); }
    @Test void untrimmedStepRejected() { expectRejected(() -> save(a, "C-1", "T", null, Frequency.WEEKLY, 30, null, " step ")); }
    @Test void step501CharactersRejected() { expectRejected(() -> save(a, "C-1", "T", null, Frequency.WEEKLY, 30, null, "s".repeat(501))); }

    @Test void twoStepsWithTheSameNumberRejected() {
        Long id = ok(a, "C-1").getId();
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO task_card_step (task_card_id, step_number, instruction) VALUES (?, 1, 'Again')", id))
                .isInstanceOf(DataAccessException.class);
    }

    @Test void stepNumberZeroRejected() {
        Long id = ok(a, "C-1").getId();
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO task_card_step (task_card_id, step_number, instruction) VALUES (?, 0, 'Zero')", id))
                .isInstanceOf(DataAccessException.class);
    }

    @Test void revisionBelowOneAndUnknownStatusOrFrequencyRejected() {
        Long id = ok(a, "C-1").getId();
        for (String sql : List.of("UPDATE task_card SET revision = 0 WHERE id = ?",
                "UPDATE task_card SET status = 'BROKEN' WHERE id = ?",
                "UPDATE task_card SET frequency = 'DAILY' WHERE id = ?")) {
            assertThatThrownBy(() -> jdbc.update(sql, id)).as(sql).isInstanceOf(DataAccessException.class);
        }
        assertThat(jdbc.update("UPDATE task_card SET revision = 2 WHERE id = ?", id)).isEqualTo(1);
    }

    @Test void businessIdLeadsTheUniqueCodeIndex() {
        List<String> names = jdbc.queryForList(
                "SELECT INDEX_NAME FROM INFORMATION_SCHEMA.INDEX_COLUMNS"
                        + " WHERE TABLE_NAME = 'TASK_CARD' AND COLUMN_NAME = 'BUSINESS_ID' AND ORDINAL_POSITION = 1",
                String.class);
        assertThat(names).anyMatch(n -> n.startsWith("UK_TASK_CARD_BUSINESS_CODE"));
    }
}
