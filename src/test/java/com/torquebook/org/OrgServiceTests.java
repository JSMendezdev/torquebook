package com.torquebook.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Department;
import com.torquebook.domain.DepartmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** Every name rule, run for both departments and work centers. Rolled back after each test. */
@SpringBootTest
@Transactional
class OrgServiceTests {

    enum Kind { DEPARTMENT, WORK_CENTER }

    @Autowired OrgService service;
    @Autowired BusinessRepository businesses;
    @Autowired DepartmentRepository departments;

    Business a;
    Business b;
    Department deptA;
    Department deptB;

    @BeforeEach
    void setUp() {
        a = businesses.save(new Business("Test Business A"));
        b = businesses.save(new Business("Test Business B"));
        deptA = service.createDepartment(a, "Parent A");
        deptB = service.createDepartment(b, "Parent B");
    }

    /** Creates one item of the given kind and returns the saved name. */
    private String create(Kind kind, Business business, String name) {
        return switch (kind) {
            case DEPARTMENT -> service.createDepartment(business, name).getName();
            case WORK_CENTER -> service.createWorkCenter(business,
                    business == a ? deptA : deptB, name).getName();
        };
    }

    @ParameterizedTest @EnumSource(Kind.class)
    void trimsSpacesBeforeSaving(Kind kind) {
        assertThat(create(kind, a, "   Garage   ")).isEqualTo("Garage");
    }

    @ParameterizedTest @EnumSource(Kind.class)
    void rejectsEmpty(Kind kind) {
        assertThatThrownBy(() -> create(kind, a, "")).isInstanceOf(InvalidNameException.class);
    }

    @ParameterizedTest @EnumSource(Kind.class)
    void rejectsWhitespaceOnly(Kind kind) {
        assertThatThrownBy(() -> create(kind, a, "   \t ")).isInstanceOf(InvalidNameException.class);
    }

    @ParameterizedTest @EnumSource(Kind.class)
    void rejectsNull(Kind kind) {
        assertThatThrownBy(() -> create(kind, a, null)).isInstanceOf(InvalidNameException.class);
    }

    @ParameterizedTest @EnumSource(Kind.class)
    void rejects101Characters(Kind kind) {
        assertThatThrownBy(() -> create(kind, a, "x".repeat(101)))
                .isInstanceOf(InvalidNameException.class);
    }

    @ParameterizedTest @EnumSource(Kind.class)
    void accepts100Characters(Kind kind) {
        assertThat(create(kind, a, "x".repeat(100))).hasSize(100);
    }

    @ParameterizedTest @EnumSource(Kind.class)
    void rejectsDuplicateInSameBusiness(Kind kind) {
        create(kind, a, "Garage");
        assertThatThrownBy(() -> create(kind, a, "Garage")).isInstanceOf(DuplicateNameException.class);
    }

    @ParameterizedTest @EnumSource(Kind.class)
    void rejectsDuplicateWithDifferentLetterCase(Kind kind) {
        create(kind, a, "Garage");
        assertThatThrownBy(() -> create(kind, a, "gARAGE")).isInstanceOf(DuplicateNameException.class);
    }

    @ParameterizedTest @EnumSource(Kind.class)
    void rejectsDuplicateThatOnlyDiffersBySpaces(Kind kind) {
        create(kind, a, "Garage");
        assertThatThrownBy(() -> create(kind, a, "  garage ")).isInstanceOf(DuplicateNameException.class);
    }

    @ParameterizedTest @EnumSource(Kind.class)
    void allowsSameNameInAnotherBusiness(Kind kind) {
        create(kind, a, "Garage");
        assertThat(create(kind, b, "Garage")).isEqualTo("Garage");
    }

    @org.junit.jupiter.api.Test
    void workCenterMustUseADepartmentOfTheSameBusiness() {
        assertThatThrownBy(() -> service.createWorkCenter(a, deptB, "Bay 1"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
