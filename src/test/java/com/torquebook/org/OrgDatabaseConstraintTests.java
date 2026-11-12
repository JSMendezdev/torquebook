package com.torquebook.org;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Department;
import com.torquebook.domain.DepartmentRepository;
import com.torquebook.domain.WorkCenter;
import com.torquebook.domain.WorkCenterRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

/**
 * Goes around OrgService and saves straight through the repositories, to prove the DATABASE
 * rejects bad data even if the application code is bypassed.
 */
@SpringBootTest
@Transactional
class OrgDatabaseConstraintTests {

    @Autowired BusinessRepository businesses;
    @Autowired DepartmentRepository departments;
    @Autowired WorkCenterRepository workCenters;

    Business a;
    Business b;
    Department parentA;
    Department parentB;

    @BeforeEach
    void setUp() {
        a = businesses.save(new Business("DB Test A"));
        b = businesses.save(new Business("DB Test B"));
        parentA = departments.saveAndFlush(new Department(a, "Parent A"));
        parentB = departments.saveAndFlush(new Department(b, "Parent B"));
    }

    private void saveDepartment(Business biz, String name) {
        departments.saveAndFlush(new Department(biz, name));
    }

    private void saveWorkCenter(Business biz, String name) {
        workCenters.saveAndFlush(new WorkCenter(biz, biz == a ? parentA : parentB, name));
    }

    private void expectRejected(Runnable save) {
        assertThatThrownBy(save::run).isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---- departments ----
    @Test void departmentNullNameRejected() { expectRejected(() -> saveDepartment(a, null)); }
    @Test void departmentEmptyNameRejected() { expectRejected(() -> saveDepartment(a, "")); }
    @Test void departmentWhitespaceOnlyRejected() { expectRejected(() -> saveDepartment(a, "   ")); }
    @Test void departmentUntrimmedNameRejected() { expectRejected(() -> saveDepartment(a, " Garage ")); }
    @Test void department101CharactersRejected() { expectRejected(() -> saveDepartment(a, "x".repeat(101))); }
    @Test void department100CharactersAccepted() { saveDepartment(a, "x".repeat(100)); }
    @Test void departmentDuplicateRejected() {
        saveDepartment(a, "Garage");
        expectRejected(() -> saveDepartment(a, "Garage"));
    }
    @Test void departmentDuplicateDifferentCaseRejected() {
        saveDepartment(a, "Garage");
        expectRejected(() -> saveDepartment(a, "GARAGE"));
    }
    @Test void departmentSameNameOtherBusinessAccepted() {
        saveDepartment(a, "Garage");
        saveDepartment(b, "Garage");
    }

    // ---- work centers ----
    @Test void workCenterNullNameRejected() { expectRejected(() -> saveWorkCenter(a, null)); }
    @Test void workCenterEmptyNameRejected() { expectRejected(() -> saveWorkCenter(a, "")); }
    @Test void workCenterWhitespaceOnlyRejected() { expectRejected(() -> saveWorkCenter(a, "   ")); }
    @Test void workCenterUntrimmedNameRejected() { expectRejected(() -> saveWorkCenter(a, " Bay ")); }
    @Test void workCenter101CharactersRejected() { expectRejected(() -> saveWorkCenter(a, "x".repeat(101))); }
    @Test void workCenter100CharactersAccepted() { saveWorkCenter(a, "x".repeat(100)); }
    @Test void workCenterDuplicateRejected() {
        saveWorkCenter(a, "Bay 1");
        expectRejected(() -> saveWorkCenter(a, "Bay 1"));
    }
    @Test void workCenterDuplicateDifferentCaseRejected() {
        saveWorkCenter(a, "Bay 1");
        expectRejected(() -> saveWorkCenter(a, "BAY 1"));
    }
    @Test void workCenterSameNameOtherBusinessAccepted() {
        saveWorkCenter(a, "Bay 1");
        saveWorkCenter(b, "Bay 1");
    }

    // ---- OrgService says "duplicate" only when the unique-name rule is what failed ----
    @Test void departmentNameViolationIsReportedAsDuplicate() {
        saveDepartment(a, "Garage");
        try {
            saveDepartment(a, "garage");
        } catch (DataIntegrityViolationException e) {
            org.assertj.core.api.Assertions.assertThat(
                    OrgService.translate(e, Department.UK_NAME, "department", "garage"))
                    .isInstanceOf(DuplicateNameException.class);
            return;
        }
        throw new AssertionError("expected the database to reject the duplicate department");
    }

    @Test void workCenterNameViolationIsReportedAsDuplicate() {
        saveWorkCenter(a, "Bay 1");
        try {
            saveWorkCenter(a, "bay 1");
        } catch (DataIntegrityViolationException e) {
            org.assertj.core.api.Assertions.assertThat(
                    OrgService.translate(e, WorkCenter.UK_NAME, "work center", "bay 1"))
                    .isInstanceOf(DuplicateNameException.class);
            return;
        }
        throw new AssertionError("expected the database to reject the duplicate work center");
    }

    @Test void otherDepartmentViolationsAreNotMislabelledAsDuplicates() {
        try {
            saveDepartment(a, "x".repeat(101));
        } catch (DataIntegrityViolationException e) {
            org.assertj.core.api.Assertions.assertThat(
                    OrgService.translate(e, Department.UK_NAME, "department", "x")).isSameAs(e);
            return;
        }
        throw new AssertionError("expected the database to reject the over-length name");
    }

    @Test void otherWorkCenterViolationsAreNotMislabelledAsDuplicates() {
        try {
            saveWorkCenter(a, "   ");
        } catch (DataIntegrityViolationException e) {
            org.assertj.core.api.Assertions.assertThat(
                    OrgService.translate(e, WorkCenter.UK_NAME, "work center", "x")).isSameAs(e);
            return;
        }
        throw new AssertionError("expected the database to reject the blank name");
    }
}
