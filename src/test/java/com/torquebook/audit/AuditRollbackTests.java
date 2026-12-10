package com.torquebook.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.AuditAction;
import com.torquebook.domain.AuditEventRepository;
import com.torquebook.domain.DepartmentRepository;
import com.torquebook.org.OrgService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Step 14: a log line and the change it describes are saved together or not at all.
 * NOT rolled back by the test framework: each case runs its own real transaction and makes
 * it fail on purpose after the change and its log line were written.
 */
@SpringBootTest
class AuditRollbackTests {

    @Autowired AuditLog audit;
    @Autowired AuditEventRepository events;
    @Autowired AppUserRepository users;
    @Autowired DepartmentRepository departments;
    @Autowired OrgService org;
    @Autowired TransactionTemplate tx;

    @Test
    void whenTheChangeIsRolledBackItsLogLineGoesToo() {
        AppUser admin = users.findByUsername("demo.admin").orElseThrow();
        long linesBefore = events.count();
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            org.createDepartment(admin, "Rolled Back Dept");
            audit.record(admin, AuditAction.LOGIN, "Also rolled back.");
            assertThat(events.count()).isEqualTo(linesBefore + 2);   // both visible inside the transaction
            throw new IllegalStateException("fail on purpose");
        })).hasMessage("fail on purpose");
        assertThat(events.count()).isEqualTo(linesBefore);
        assertThat(departments.existsByBusinessAndNameKey(admin.getBusiness(), "rolled back dept")).isFalse();
    }
}
