package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.TaskCardRepository;
import com.torquebook.domain.TaskCardStep;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.stream.Collectors;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * The four fixed sample task cards.
 *
 * The last column is a fingerprint (a short SHA-256 hash) of ALL of a card's text at a given
 * revision. If someone edits a seeded card's text, the fingerprint changes and this test
 * fails. The fix is NOT to paste in the new fingerprint alone: raise the card's revision too,
 * so old instructions are never silently overwritten (REQUIREMENTS.md, "Task cards").
 */
@SpringBootTest
@Transactional
class TaskCardSeedTests {

    @Autowired TaskCardService service;
    @Autowired TaskCardRepository cards;
    @Autowired AppUserRepository users;

    static String fingerprint(TaskCard c) throws Exception {
        String text = String.join("|", c.getCardCode(), c.getTitle(), String.valueOf(c.getAppliesTo()),
                c.getFrequency().name(), String.valueOf(c.getEstimatedMinutes()), String.valueOf(c.getTools()),
                String.valueOf(c.getMaterials()), String.valueOf(c.getSafety()),
                c.getSteps().stream().map(s -> s.getStepNumber() + "." + s.getInstruction()).collect(Collectors.joining("|")));
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(hash).substring(0, 16);
    }

    @ParameterizedTest
    @CsvSource({
        "tc-001, Air Compressor - Monthly Inspection, MONTHLY, 30, 8, 1, 22060229a281220e",
        "tc-002, Backup Generator - Quarterly Load Test, QUARTERLY, 60, 7, 1, 4fc1d4eac1bf0027",
        "tc-003, Ventilation Fan - Quarterly Belt and Bearing Check, QUARTERLY, 40, 8, 1, 0ff8a72f1b963162",
        "tc-004, Hydraulic Pump - Weekly Fluid and Leak Check, WEEKLY, 15, 6, 1, 677c5c03ee2822f0"
    })
    void sampleCardIsSeededAndItsTextMatchesItsRevision(String codeKey, String title, String frequency,
            int minutes, int stepCount, int revision, String expectedFingerprint) throws Exception {
        AppUser admin = users.findByUsername("demo.admin").orElseThrow();
        Long id = cards.findByBusinessAndCodeKey(admin.getBusiness(), codeKey).orElseThrow().getId();
        TaskCard c = service.requireFor(admin, id);
        assertThat(c.getTitle()).isEqualTo(title);
        assertThat(c.getFrequency().name()).isEqualTo(frequency);
        assertThat(c.getEstimatedMinutes()).isEqualTo(minutes);
        assertThat(c.getSteps()).hasSize(stepCount);
        assertThat(c.getSteps()).extracting(TaskCardStep::getStepNumber).first().isEqualTo(1);
        assertThat(c.isActive()).isTrue();
        assertThat(c.getRevision()).isEqualTo(revision);
        assertThat(fingerprint(c))
                .as("Text of %s changed. Raise its revision, then update the revision and fingerprint here.", codeKey)
                .isEqualTo(expectedFingerprint);
    }

    @org.junit.jupiter.api.Test
    void exactlyFourCardsAreSeeded() {
        AppUser admin = users.findByUsername("demo.admin").orElseThrow();
        assertThat(service.listFor(admin, "", 0).getContent()).extracting(TaskCard::getCardCode)
                .containsExactly("TC-001", "TC-002", "TC-003", "TC-004");
    }
}
