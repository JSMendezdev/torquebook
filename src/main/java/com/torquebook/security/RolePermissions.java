package com.torquebook.security;

import static com.torquebook.security.Permission.*;

import com.torquebook.domain.Role;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The approved permission table, in code. This is the ROLE part of authorization only.
 *
 * Scope checks (a Department Manager only within their department, a Supervisor only within
 * their work center, "assigned" meaning assigned to me) need the org structure and tasks and
 * are added in build steps 3, 6 and 7. See REQUIREMENTS.md, "Scope checks still to add".
 */
public final class RolePermissions {

    private static final Map<Role, Set<Permission>> TABLE = new EnumMap<>(Role.class);

    static {
        TABLE.put(Role.ADMINISTRATOR, EnumSet.allOf(Permission.class));
        TABLE.put(Role.DEPARTMENT_MANAGER, EnumSet.of(
                VIEW_DEPARTMENT, VIEW_WORK_CENTER, VIEW_ASSIGNED,
                ASSIGN_MAINTENANCE, TRIGGER_INSPECTION, RECORD_SPOT_CHECK,
                VIEW_EQUIPMENT, REGISTER_EQUIPMENT, EDIT_EQUIPMENT, SCHEDULE_MAINTENANCE));
        TABLE.put(Role.WORK_CENTER_SUPERVISOR, EnumSet.of(
                VIEW_WORK_CENTER, VIEW_ASSIGNED,
                RECORD_COMPLETION, ASSIGN_MAINTENANCE, RECORD_SPOT_CHECK,
                VIEW_EQUIPMENT, SCHEDULE_MAINTENANCE));
        // A Technician may view equipment only on maintenance assigned to them. Assignment
        // arrives in Step 6, so until then their equipment list is empty (see EquipmentService).
        TABLE.put(Role.TECHNICIAN, EnumSet.of(VIEW_ASSIGNED, RECORD_COMPLETION, VIEW_EQUIPMENT));
    }

    private RolePermissions() {}

    public static Set<Permission> forRole(Role role) {
        return java.util.Collections.unmodifiableSet(TABLE.get(role));
    }

    public static boolean has(Role role, Permission permission) {
        return TABLE.get(role).contains(permission);
    }
}
