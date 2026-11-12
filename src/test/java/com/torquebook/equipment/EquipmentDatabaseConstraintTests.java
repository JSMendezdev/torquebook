package com.torquebook.equipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Department;
import com.torquebook.domain.DepartmentRepository;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.EquipmentRepository;
import com.torquebook.domain.WorkCenter;
import com.torquebook.domain.WorkCenterRepository;
import com.torquebook.org.DuplicateNameException;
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
 * Goes around EquipmentService and writes straight to the database, to prove the DATABASE
 * rejects bad data even if the application code is bypassed.
 */
@SpringBootTest
@Transactional
class EquipmentDatabaseConstraintTests {

    @Autowired BusinessRepository businesses;
    @Autowired DepartmentRepository departments;
    @Autowired WorkCenterRepository workCenters;
    @Autowired EquipmentRepository equipment;
    @Autowired JdbcTemplate jdbc;

    Business a;
    Business b;
    WorkCenter wcA;
    WorkCenter wcB;
    int counter;

    @BeforeEach
    void setUp() {
        a = businesses.save(new Business("Equip DB A"));
        b = businesses.save(new Business("Equip DB B"));
        Department da = departments.saveAndFlush(new Department(a, "DB Dept A"));
        Department db = departments.saveAndFlush(new Department(b, "DB Dept B"));
        wcA = workCenters.saveAndFlush(new WorkCenter(a, da, "DB WC A"));
        wcB = workCenters.saveAndFlush(new WorkCenter(b, db, "DB WC B"));
    }

    private String unique() { return "u" + (++counter); }

    private Equipment save(Business biz, WorkCenter wc, String name, String code,
                           String manufacturer, String model, String serial) {
        return equipment.saveAndFlush(new Equipment(biz, wc, name, code, manufacturer, model, serial));
    }

    private Equipment saveNamed(Business biz, String name) {
        return save(biz, biz == a ? wcA : wcB, name, unique(), null, null, null);
    }

    private Equipment saveCoded(Business biz, String code) {
        return save(biz, biz == a ? wcA : wcB, unique(), code, null, null, null);
    }

    private void expectRejected(Runnable write) {
        assertThatThrownBy(write::run).isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---- name ----
    @Test void nullNameRejected() { expectRejected(() -> saveNamed(a, null)); }
    @Test void emptyNameRejected() { expectRejected(() -> saveNamed(a, "")); }
    @Test void whitespaceOnlyNameRejected() { expectRejected(() -> saveNamed(a, "   ")); }
    @Test void untrimmedNameRejected() { expectRejected(() -> saveNamed(a, " Fan ")); }
    @Test void name101CharactersRejected() { expectRejected(() -> saveNamed(a, "x".repeat(101))); }
    @Test void name100CharactersAccepted() { saveNamed(a, "x".repeat(100)); }
    @Test void duplicateNameRejected() {
        saveNamed(a, "Fan");
        expectRejected(() -> saveNamed(a, "Fan"));
    }
    @Test void duplicateNameDifferentCaseRejected() {
        saveNamed(a, "Fan");
        expectRejected(() -> saveNamed(a, "FAN"));
    }
    @Test void sameNameOtherBusinessAccepted() {
        saveNamed(a, "Fan");
        saveNamed(b, "Fan");
    }

    // ---- equipment code ----
    @Test void nullCodeRejected() { expectRejected(() -> saveCoded(a, null)); }
    @Test void emptyCodeRejected() { expectRejected(() -> saveCoded(a, "")); }
    @Test void whitespaceOnlyCodeRejected() { expectRejected(() -> saveCoded(a, "   ")); }
    @Test void untrimmedCodeRejected() { expectRejected(() -> saveCoded(a, " EQ-1 ")); }
    @Test void code101CharactersRejected() { expectRejected(() -> saveCoded(a, "x".repeat(101))); }
    @Test void code100CharactersAccepted() { saveCoded(a, "x".repeat(100)); }
    @Test void duplicateCodeRejected() {
        saveCoded(a, "EQ-1");
        expectRejected(() -> saveCoded(a, "EQ-1"));
    }
    @Test void duplicateCodeDifferentCaseRejected() {
        saveCoded(a, "EQ-1");
        expectRejected(() -> saveCoded(a, "eq-1"));
    }
    @Test void sameCodeOtherBusinessAccepted() {
        saveCoded(a, "EQ-1");
        saveCoded(b, "EQ-1");
    }

    // ---- optional fields ----
    @Test void optionalFieldsMayBeNull() { save(a, wcA, "Fan", "EQ-1", null, null, null); }
    @Test void emptyManufacturerRejectedMustBeNull() { expectRejected(() -> save(a, wcA, "Fan", "EQ-1", "", null, null)); }
    @Test void untrimmedModelRejected() { expectRejected(() -> save(a, wcA, "Fan", "EQ-1", null, " VF-12 ", null)); }
    @Test void whitespaceOnlySerialRejected() { expectRejected(() -> save(a, wcA, "Fan", "EQ-1", null, null, "  ")); }
    @Test void manufacturer101CharactersRejected() { expectRejected(() -> save(a, wcA, "Fan", "EQ-1", "x".repeat(101), null, null)); }
    @Test void model101CharactersRejected() { expectRejected(() -> save(a, wcA, "Fan", "EQ-1", null, "x".repeat(101), null)); }
    @Test void serial101CharactersRejected() { expectRejected(() -> save(a, wcA, "Fan", "EQ-1", null, null, "x".repeat(101))); }
    @Test void optionalFieldsMayRepeat() {
        save(a, wcA, "Fan 1", "EQ-1", "Maker", "M1", "S1");
        save(a, wcA, "Fan 2", "EQ-2", "Maker", "M1", "S1");
    }

    // ---- work center and status ----
    @Test void nullWorkCenterRejected() {
        expectRejected(() -> equipment.saveAndFlush(new Equipment(a, null, "Fan", "EQ-1", null, null, null)));
    }

    @Test void nullStatusRejected() {
        Long id = saveNamed(a, "Fan").getId();
        assertThatThrownBy(() -> jdbc.update("UPDATE equipment SET status = NULL WHERE id = ?", id))
                .isInstanceOf(DataAccessException.class);
    }

    @Test void unknownStatusRejected() {
        Long id = saveNamed(a, "Fan").getId();
        assertThatThrownBy(() -> jdbc.update("UPDATE equipment SET status = 'BROKEN' WHERE id = ?", id))
                .isInstanceOf(DataAccessException.class);
    }

    @Test void knownStatusAccepted() {
        Long id = saveNamed(a, "Fan").getId();
        assertThat(jdbc.update("UPDATE equipment SET status = 'RETIRED' WHERE id = ?", id)).isEqualTo(1);
    }

    // ---- the service can tell WHICH rule the database enforced ----
    @Test void databaseNameViolationIsReportedAsDuplicateName() {
        saveNamed(a, "Fan");
        try {
            saveNamed(a, "fan");
        } catch (DataIntegrityViolationException e) {
            assertThat(EquipmentService.translate(e, "fan", "c"))
                    .isInstanceOf(DuplicateNameException.class).hasMessageContaining("named");
            return;
        }
        throw new AssertionError("expected the database to reject the duplicate name");
    }

    @Test void databaseCodeViolationIsReportedAsDuplicateCode() {
        saveCoded(a, "EQ-1");
        try {
            saveCoded(a, "eq-1");
        } catch (DataIntegrityViolationException e) {
            assertThat(EquipmentService.translate(e, "n", "eq-1"))
                    .isInstanceOf(DuplicateNameException.class).hasMessageContaining("code");
            return;
        }
        throw new AssertionError("expected the database to reject the duplicate code");
    }

    @Test void otherDatabaseViolationsAreNotMislabelledAsDuplicates() {
        try {
            saveNamed(a, "x".repeat(101));
        } catch (DataIntegrityViolationException e) {
            assertThat(EquipmentService.translate(e, "n", "c")).isSameAs(e);
            return;
        }
        throw new AssertionError("expected the database to reject the over-length name");
    }

    // ---- indexes (read from the database's own catalog) ----
    private List<String> indexesStartingWith(String column) {
        return jdbc.queryForList(
                "SELECT INDEX_NAME FROM INFORMATION_SCHEMA.INDEX_COLUMNS"
                        + " WHERE TABLE_NAME = 'EQUIPMENT' AND COLUMN_NAME = ? AND ORDINAL_POSITION = 1",
                String.class, column);
    }

    @Test void workCenterForeignKeyHasItsDeclaredIndex() {
        assertThat(indexesStartingWith("WORK_CENTER_ID")).contains("IDX_EQUIPMENT_WORK_CENTER");
    }

    @Test void businessIdLeadsBothUniqueIndexes() {
        List<String> names = indexesStartingWith("BUSINESS_ID");
        assertThat(names).anyMatch(n -> n.startsWith("UK_EQUIPMENT_BUSINESS_NAME"));
        assertThat(names).anyMatch(n -> n.startsWith("UK_EQUIPMENT_BUSINESS_CODE"));
    }
}
