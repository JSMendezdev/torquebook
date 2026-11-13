package com.torquebook.equipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.EquipmentStatus;
import com.torquebook.domain.Role;
import com.torquebook.domain.WorkCenter;
import com.torquebook.org.DuplicateNameException;
import com.torquebook.org.InvalidNameException;
import com.torquebook.org.OrgService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every text rule, run for both required fields (name and code). While one field is under
 * test the other gets a fresh unique value, so a failure can only come from the tested field.
 */
@SpringBootTest
@Transactional
class EquipmentServiceTests {

    enum Field { NAME, CODE }

    @Autowired EquipmentService service;
    @Autowired OrgService org;
    @Autowired BusinessRepository businesses;
    @Autowired AppUserRepository users;

    Business a;
    Business b;
    WorkCenter wcA;
    WorkCenter wcB;
    AppUser adminA;
    AppUser adminB;
    int counter;

    @BeforeEach
    void setUp() {
        a = businesses.save(new Business("Equip Test A"));
        b = businesses.save(new Business("Equip Test B"));
        wcA = org.createWorkCenter(a, org.createDepartment(a, "Dept A"), "WC A");
        wcB = org.createWorkCenter(b, org.createDepartment(b, "Dept B"), "WC B");
        adminA = users.save(new AppUser(a, "equip.admin.a", "h", "Admin A", Role.ADMINISTRATOR));
        adminB = users.save(new AppUser(b, "equip.admin.b", "h", "Admin B", Role.ADMINISTRATOR));
    }

    private Equipment register(Field field, Business business, String value) {
        String other = "other-" + (++counter);
        EquipmentInput input = field == Field.NAME
                ? new EquipmentInput(value, other, null, null, null)
                : new EquipmentInput(other, value, null, null, null);
        return service.register(business == a ? adminA : adminB, (business == a ? wcA : wcB).getId(), input);
    }

    private static String valueOf(Field field, Equipment e) {
        return field == Field.NAME ? e.getName() : e.getEquipmentCode();
    }

    // ---- required fields: name and code ----
    @ParameterizedTest @EnumSource(Field.class)
    void trimsSpacesBeforeSaving(Field f) {
        assertThat(valueOf(f, register(f, a, "   Pump 7   "))).isEqualTo("Pump 7");
    }

    @ParameterizedTest @EnumSource(Field.class)
    void rejectsEmpty(Field f) {
        assertThatThrownBy(() -> register(f, a, "")).isInstanceOf(InvalidNameException.class);
    }

    @ParameterizedTest @EnumSource(Field.class)
    void rejectsWhitespaceOnly(Field f) {
        assertThatThrownBy(() -> register(f, a, "  \t ")).isInstanceOf(InvalidNameException.class);
    }

    @ParameterizedTest @EnumSource(Field.class)
    void rejectsNonBreakingSpaceOnly(Field f) {
        assertThatThrownBy(() -> register(f, a, " ")).isInstanceOf(InvalidNameException.class);
    }

    @ParameterizedTest @EnumSource(Field.class)
    void rejectsNull(Field f) {
        assertThatThrownBy(() -> register(f, a, null)).isInstanceOf(InvalidNameException.class);
    }

    @ParameterizedTest @EnumSource(Field.class)
    void rejects101Characters(Field f) {
        assertThatThrownBy(() -> register(f, a, "x".repeat(101))).isInstanceOf(InvalidNameException.class);
    }

    @ParameterizedTest @EnumSource(Field.class)
    void accepts100Characters(Field f) {
        assertThat(valueOf(f, register(f, a, "x".repeat(100)))).hasSize(100);
    }

    // ---- duplicates: the CODE must be unique per business, the NAME need not be ----
    @Test
    void rejectsDuplicateCodeInSameBusiness() {
        register(Field.CODE, a, "EQ-7");
        assertThatThrownBy(() -> register(Field.CODE, a, "EQ-7")).isInstanceOf(DuplicateNameException.class);
    }

    @Test
    void rejectsDuplicateCodeWithDifferentLetterCase() {
        register(Field.CODE, a, "EQ-7");
        assertThatThrownBy(() -> register(Field.CODE, a, "eq-7")).isInstanceOf(DuplicateNameException.class);
    }

    @Test
    void rejectsDuplicateCodeThatOnlyDiffersBySpaces() {
        register(Field.CODE, a, "EQ-7");
        assertThatThrownBy(() -> register(Field.CODE, a, "  eq-7 ")).isInstanceOf(DuplicateNameException.class);
    }

    @Test
    void allowsIdenticalNamesInSameBusiness() {
        Equipment first = register(Field.NAME, a, "Air Compressor");
        Equipment second = register(Field.NAME, a, "Air Compressor");
        Equipment third = register(Field.NAME, a, "  AIR compressor ");
        assertThat(second.getName()).isEqualTo("Air Compressor");
        assertThat(third.getName()).isEqualTo("AIR compressor");
        assertThat(java.util.Set.of(first.getId(), second.getId(), third.getId())).hasSize(3);
    }

    @Test
    void identicalNamesStillNeedDifferentCodes() {
        service.register(adminA, wcA.getId(), new EquipmentInput("Air Compressor", "EQ-1", null, null, null));
        assertThatThrownBy(() -> service.register(adminA, wcA.getId(),
                new EquipmentInput("Air Compressor", "eq-1", null, null, null)))
                .isInstanceOf(DuplicateNameException.class);
    }

    @ParameterizedTest @EnumSource(Field.class)
    void allowsSameValueInAnotherBusiness(Field f) {
        register(f, a, "Pump 7");
        assertThat(valueOf(f, register(f, b, "Pump 7"))).isEqualTo("Pump 7");
    }

    @Test
    void errorMessagesSayWhichFieldIsWrong() {
        assertThatThrownBy(() -> register(Field.NAME, a, " ")).hasMessage("Equipment name is required.");
        assertThatThrownBy(() -> register(Field.CODE, a, " ")).hasMessage("Equipment code is required.");
        register(Field.CODE, a, "EQ-9");
        assertThatThrownBy(() -> register(Field.CODE, a, "eq-9"))
                .hasMessage("Equipment code \"eq-9\" is already in use.");
    }

    @Test
    void sameTextMayBeUsedAsNameOfOneMachineAndCodeOfAnother() {
        register(Field.NAME, a, "AC-200");
        assertThat(register(Field.CODE, a, "AC-200").getEquipmentCode()).isEqualTo("AC-200");
    }

    // ---- optional fields ----
    @Test
    void optionalFieldsAreTrimmedAndBlankBecomesNull() {
        Equipment e = service.register(adminA, wcA.getId(),
                new EquipmentInput("Fan", "EQ-1", "  Acme Fictional  ", "   ", " "));
        assertThat(e.getManufacturer()).isEqualTo("Acme Fictional");
        assertThat(e.getModel()).isNull();
        assertThat(e.getSerialNumber()).isNull();
    }

    @Test
    void optionalFieldsMayBeNull() {
        Equipment e = service.register(adminA, wcA.getId(), new EquipmentInput("Fan", "EQ-1", null, null, null));
        assertThat(e.getManufacturer()).isNull();
        assertThat(e.getModel()).isNull();
        assertThat(e.getSerialNumber()).isNull();
    }

    @Test
    void optionalFieldsOver100CharactersAreRejected() {
        String tooLong = "x".repeat(101);
        assertThatThrownBy(() -> service.register(adminA, wcA.getId(), new EquipmentInput("F1", "C1", tooLong, null, null)))
                .hasMessage("Manufacturer must be 100 characters or fewer.");
        assertThatThrownBy(() -> service.register(adminA, wcA.getId(), new EquipmentInput("F2", "C2", null, tooLong, null)))
                .hasMessage("Model must be 100 characters or fewer.");
        assertThatThrownBy(() -> service.register(adminA, wcA.getId(), new EquipmentInput("F3", "C3", null, null, tooLong)))
                .hasMessage("Serial number must be 100 characters or fewer.");
    }

    @Test
    void optionalFieldsAccept100CharactersAndMayRepeatAcrossMachines() {
        String max = "x".repeat(100);
        service.register(adminA, wcA.getId(), new EquipmentInput("F1", "C1", max, max, max));
        Equipment second = service.register(adminA, wcA.getId(), new EquipmentInput("F2", "C2", max, max, max));
        assertThat(second.getSerialNumber()).hasSize(100);
    }

    // ---- status and work center ----
    @Test
    void newEquipmentIsActive() {
        assertThat(register(Field.NAME, a, "Fan").getStatus()).isEqualTo(EquipmentStatus.ACTIVE);
    }

    @Test
    void workCenterIsRequired() {
        assertThatThrownBy(() -> service.register(adminA, null, new EquipmentInput("Fan", "EQ-1", null, null, null)))
                .isInstanceOf(WorkCenterNotAllowedException.class);
    }

    @Test
    void workCenterOfAnotherBusinessIsRejected() {
        assertThatThrownBy(() -> service.register(adminA, wcB.getId(), new EquipmentInput("Fan", "EQ-1", null, null, null)))
                .isInstanceOf(WorkCenterNotAllowedException.class);
    }

    @Test
    void equipmentKeepsItsWorkCenterAndBusiness() {
        Equipment e = register(Field.NAME, a, "Fan");
        assertThat(e.getWorkCenter().getName()).isEqualTo("WC A");
        assertThat(e.getBusiness().getId()).isEqualTo(a.getId());
    }
}
