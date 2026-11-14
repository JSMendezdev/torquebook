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
                    VIEW_ASSIGNED, ASSIGN_MAINTENANCE, TRIGGER_INSPECTION, RECORD_SPOT_CHECK,
                    VIEW_EQUIPMENT, REGISTER_EQUIPMENT, EDIT_EQUIPMENT, SCHEDULE_MAINTENANCE),
            Role.WORK_CENTER_SUPERVISOR, EnumSet.of(VIEW_WORK_CENTER, VIEW_ASSIGNED,
                    RECORD_COMPLETION, ASSIGN_MAINTENANCE, RECORD_SPOT_CHECK, VIEW_EQUIPMENT,
                    SCHEDULE_MAINTENANCE),
            Role.TECHNICIAN, EnumSet.of(VIEW_ASSIGNED, RECORD_COMPLETION, VIEW_EQUIPMENT));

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
                .containsExactlyInAnyOrder(VIEW_ASSIGNED, RECORD_COMPLETION, VIEW_EQUIPMENT);
    }

    @Test
    void scheduleMaintenanceMatchesThePermissionApprovedOnNov12() {
        assertThat(RolePermissions.has(Role.ADMINISTRATOR, SCHEDULE_MAINTENANCE)).isTrue();
        assertThat(RolePermissions.has(Role.DEPARTMENT_MANAGER, SCHEDULE_MAINTENANCE)).isTrue();
        assertThat(RolePermissions.has(Role.WORK_CENTER_SUPERVISOR, SCHEDULE_MAINTENANCE)).isTrue();
        assertThat(RolePermissions.has(Role.TECHNICIAN, SCHEDULE_MAINTENANCE)).isFalse();
    }

    @Test
    void equipmentPermissionsMatchTheTableApprovedOnNov11() {
        for (Role role : Role.values()) {
            boolean admin = role == Role.ADMINISTRATOR;
            boolean manager = role == Role.DEPARTMENT_MANAGER;
            assertThat(RolePermissions.has(role, VIEW_EQUIPMENT)).as("view %s", role).isTrue();
            assertThat(RolePermissions.has(role, REGISTER_EQUIPMENT)).as("register %s", role).isEqualTo(admin || manager);
            assertThat(RolePermissions.has(role, EDIT_EQUIPMENT)).as("edit %s", role).isEqualTo(admin || manager);
            assertThat(RolePermissions.has(role, RETIRE_EQUIPMENT)).as("retire %s", role).isEqualTo(admin);
        }
    }
}
