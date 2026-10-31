package com.torquebook.security;

import static com.torquebook.security.Permission.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.torquebook.domain.Role;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The approved permission table written out independently of the production code, so a
 * mistake in RolePermissions is caught. Checks every role against every permission.
 */
class RolePermissionsTests {

    private static final Map<Role, Set<Permission>> APPROVED = Map.of(
            Role.ADMINISTRATOR, EnumSet.allOf(Permission.class),
            Role.DEPARTMENT_MANAGER, EnumSet.of(VIEW_DEPARTMENT, VIEW_WORK_CENTER,
                    VIEW_ASSIGNED, ASSIGN_MAINTENANCE, TRIGGER_INSPECTION, RECORD_SPOT_CHECK),
            Role.WORK_CENTER_SUPERVISOR, EnumSet.of(VIEW_WORK_CENTER, VIEW_ASSIGNED,
                    RECORD_COMPLETION, ASSIGN_MAINTENANCE, RECORD_SPOT_CHECK),
            Role.TECHNICIAN, EnumSet.of(VIEW_ASSIGNED, RECORD_COMPLETION));

    @Test
    void everyRoleAndPermissionMatchesApprovedTable() {
        for (Role role : Role.values()) {
            for (Permission p : Permission.values()) {
                assertThat(RolePermissions.has(role, p))
                        .as("%s / %s", role, p)
                        .isEqualTo(APPROVED.get(role).contains(p));
            }
        }
    }

    @Test
    void onlyAdministratorHasOrgWideViewCreateDepartmentWorkCenterAndManageUsers() {
        for (Role role : Role.values()) {
            boolean admin = role == Role.ADMINISTRATOR;
            assertThat(RolePermissions.has(role, VIEW_ORG_WIDE)).isEqualTo(admin);
            assertThat(RolePermissions.has(role, CREATE_DEPARTMENT)).isEqualTo(admin);
            assertThat(RolePermissions.has(role, CREATE_WORK_CENTER)).isEqualTo(admin);
            assertThat(RolePermissions.has(role, MANAGE_USERS)).isEqualTo(admin);
        }
    }

    @Test
    void technicianCannotAssignOrManage() {
        assertThat(RolePermissions.forRole(Role.TECHNICIAN))
                .containsExactlyInAnyOrder(VIEW_ASSIGNED, RECORD_COMPLETION);
    }
}
