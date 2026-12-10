package com.torquebook.equipment;

import com.torquebook.domain.AuditAction;
import com.torquebook.audit.AuditLog;
import com.torquebook.domain.AppUser;
import com.torquebook.domain.Business;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.EquipmentRepository;
import com.torquebook.domain.EquipmentStatus;
import com.torquebook.domain.WorkCenter;
import com.torquebook.domain.WorkCenterRepository;
import com.torquebook.org.ConstraintErrors;
import com.torquebook.org.DuplicateNameException;
import com.torquebook.org.InvalidNameException;
import com.torquebook.org.NameRules;
import com.torquebook.org.OrgScope;
import com.torquebook.org.Paging;
import com.torquebook.org.SearchText;
import com.torquebook.security.Permission;
import com.torquebook.security.RolePermissions;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Everything that reads or changes equipment. Each public method takes the logged-in user
 * (loaded from the stored account) and checks role and scope itself, so the rules hold no
 * matter which controller calls it.
 */
@Service
public class EquipmentService {

    private static final Sort BY_NAME = Sort.by("nameKey", "id");

    private final EquipmentRepository equipment;
    private final WorkCenterRepository workCenters;
    private final OrgScope scope;
    private final OpenTaskGuard openTasks;
    private final AuditLog audit;

    public EquipmentService(EquipmentRepository equipment, WorkCenterRepository workCenters,
                            OrgScope scope, OpenTaskGuard openTasks, AuditLog audit) {
        this.audit = audit;
        this.equipment = equipment;
        this.workCenters = workCenters;
        this.scope = scope;
        this.openTasks = openTasks;
    }

    /**
     * One page of the equipment this user may see. Scope is chosen here and applied by the
     * database: Administrator = own business, Department Manager = own department,
     * Supervisor = own work center. A user without the assignment their scope needs sees
     * nothing. A Technician sees only equipment that has an OPEN maintenance task assigned to
     * them; when the task is completed, cancelled or given to someone else, the machine drops
     * out of their list again.
     */
    @Transactional(readOnly = true)
    public Page<Equipment> listVisibleTo(AppUser user, String search, StatusFilter filter, int page) {
        String pattern = SearchText.containsPattern(search);
        Pageable p = Paging.page(page, BY_NAME);
        Business business = user.getBusiness();
        if (has(user, Permission.VIEW_ORG_WIDE)) {
            return equipment.searchInBusiness(business, filter.statuses(), pattern, p);
        }
        if (has(user, Permission.VIEW_DEPARTMENT)) {
            return user.getDepartment() == null ? Page.empty(p)
                    : equipment.searchInDepartment(business, user.getDepartment(), filter.statuses(), pattern, p);
        }
        if (has(user, Permission.VIEW_WORK_CENTER)) {
            return user.getWorkCenter() == null ? Page.empty(p)
                    : equipment.searchInWorkCenter(business, user.getWorkCenter(), filter.statuses(), pattern, p);
        }
        // Technician: only machines with an OPEN task assigned to them.
        return equipment.searchAssignedTo(business, user, filter.statuses(), pattern, p);
    }

    /**
     * One machine, if this user may see it. The id came from the browser, so it is never
     * trusted: the machine must be in the user's own business AND in their scope. Anything
     * else (unknown id, another business, another department or work center, or a machine a
     * Technician has no open assigned task on) throws EquipmentNotFoundException, which the
     * browser sees as 404.
     */
    @Transactional(readOnly = true)
    public Equipment requireVisibleTo(AppUser user, Long id) {
        if (id == null) {
            throw new EquipmentNotFoundException();
        }
        Equipment e = equipment.findByIdAndBusiness(id, user.getBusiness())
                .orElseThrow(EquipmentNotFoundException::new);
        // In scope by work center (Administrator, Department Manager, Supervisor), or reachable
        // through an OPEN task assigned to this user (the Technician's only way in).
        boolean visible = scope.canAccessWorkCenter(user, e.getWorkCenter())
                || openTasks.hasOpenTaskAssignedTo(e, user);
        if (!visible) {
            throw new EquipmentNotFoundException();
        }
        return e;
    }

    /** True for a role whose equipment view depends on assignment (today: the Technician). */
    public boolean seesOnlyAssignedEquipment(AppUser user) {
        return !has(user, Permission.VIEW_ORG_WIDE) && !has(user, Permission.VIEW_DEPARTMENT)
                && !has(user, Permission.VIEW_WORK_CENTER);
    }

    private static boolean has(AppUser user, Permission permission) {
        return RolePermissions.has(user.getRole(), permission);
    }

    /**
     * Registers a machine on behalf of a logged-in user. The checks are HERE, in the service,
     * so no caller (a controller today, anything else tomorrow) can skip them:
     *   1. the caller's stored role must allow registering equipment;
     *   2. the work center id, which came from the browser, must exist, be in the caller's
     *      business, and be inside the caller's scope.
     * Administrator: any work center in their business. Department Manager: only work centers
     * in their own department.
     */
    @Transactional
    public Equipment register(AppUser caller, Long workCenterId, EquipmentInput input) {
        requirePermission(caller, Permission.REGISTER_EQUIPMENT);
        WorkCenter workCenter = requireWorkCenterInScope(caller, workCenterId);
        Equipment created = create(caller.getBusiness(), workCenter, input);
        audit.record(caller, AuditAction.EQUIPMENT_REGISTERED, "Equipment " + created.getEquipmentCode() + " \""
                + created.getName() + "\" in work center \"" + workCenter.getName() + "\".");
        return created;
    }

    /**
     * Edits a machine, and moves it if a different work center is chosen. Checked here:
     *   1. the caller's role must allow editing equipment (else 403);
     *   2. the machine's CURRENT work center must be in the caller's scope (else 404);
     *   3. retired equipment is locked;
     *   4. the NEW work center id from the form must also be in the caller's scope;
     *   5. a move is refused while the machine has open maintenance tasks.
     * So a Department Manager can neither edit a machine outside their department nor move
     * one out of it.
     */
    @Transactional
    public Equipment update(AppUser caller, Long id, Long workCenterId, EquipmentInput input,
                            String statusRaw) {
        requirePermission(caller, Permission.EDIT_EQUIPMENT);
        Equipment e = requireVisibleTo(caller, id);
        if (e.isRetired()) {
            throw new EquipmentLockedException();
        }
        WorkCenter target = requireWorkCenterInScope(caller, workCenterId);
        // A machine cannot change work center while it has open tasks: those tasks were
        // scheduled for, and are visible to, the current work center. Editing other fields
        // without moving is still allowed.
        boolean moving = !target.getId().equals(e.getWorkCenter().getId());
        if (moving) {
            long open = openTasks.countOpenFor(e);
            if (open > 0) {
                throw new EquipmentHasOpenTasksException(open);
            }
        }

        String name = NameRules.normalize(input.name(), "Equipment name");
        String code = NameRules.normalize(input.equipmentCode(), "Equipment code");
        String manufacturer = NameRules.normalizeOptional(input.manufacturer(), "Manufacturer");
        String model = NameRules.normalizeOptional(input.model(), "Model");
        String serial = NameRules.normalizeOptional(input.serialNumber(), "Serial number");
        EquipmentStatus status = editableStatus(statusRaw, e.getStatus());

        if (equipment.existsByBusinessAndCodeKeyAndIdNot(e.getBusiness(), NameRules.key(code), e.getId())) {
            throw duplicateCode(code);
        }
        e.applyEdit(target, name, code, manufacturer, model, serial, status);
        Equipment saved;
        try {
            saved = equipment.saveAndFlush(e);
        } catch (DataIntegrityViolationException ex) {
            throw translate(ex, code);
        }
        audit.record(caller, AuditAction.EQUIPMENT_EDITED, "Equipment " + code + " \"" + name + "\", status "
                + status.name() + (moving ? ", moved to work center \"" + target.getName() + "\"." : "."));
        return saved;
    }

    /**
     * Retires a machine and cancels its open maintenance tasks. Administrator only. Retired is
     * final: nothing sets it back, its details are locked (see Equipment.applyEdit), and it is
     * never deleted, so its history stays readable.
     *
     * @Transactional makes this atomic: the status change and the cancellations are saved
     * together or not at all. If cancelling fails, the machine is not retired either.
     */
    @Transactional
    public RetireResult retire(AppUser caller, Long id) {
        requirePermission(caller, Permission.RETIRE_EQUIPMENT);
        Equipment e = requireVisibleTo(caller, id); // another business or unknown id: 404
        if (e.isRetired()) {
            throw new EquipmentLockedException();
        }
        e.retire();
        Equipment retired = equipment.saveAndFlush(e);
        int cancelled = openTasks.cancelAllFor(retired, "Equipment retired");
        audit.record(caller, AuditAction.EQUIPMENT_RETIRED, "Equipment " + retired.getEquipmentCode() + " \""
                + retired.getName() + "\"; open tasks cancelled: " + cancelled + ".");
        return new RetireResult(retired, cancelled);
    }

    /** An edit may switch between Active and Out of service only. Blank keeps the current one. */
    private static EquipmentStatus editableStatus(String raw, EquipmentStatus current) {
        if (raw == null || raw.isBlank()) return current;
        if (EquipmentStatus.ACTIVE.name().equals(raw)) return EquipmentStatus.ACTIVE;
        if (EquipmentStatus.OUT_OF_SERVICE.name().equals(raw)) return EquipmentStatus.OUT_OF_SERVICE;
        throw new InvalidNameException("Choose Active or Out of service.");
    }

    private void requirePermission(AppUser caller, Permission permission) {
        if (!has(caller, permission)) {
            throw new AccessDeniedException("Role " + caller.getRole() + " may not do this.");
        }
    }

    private WorkCenter requireWorkCenterInScope(AppUser caller, Long workCenterId) {
        // Looked up within the caller's business, so another business's work center is never loaded.
        WorkCenter wc = workCenterId == null ? null
                : workCenters.findByIdAndBusiness(workCenterId, caller.getBusiness()).orElse(null);
        if (wc == null || !scope.canAccessWorkCenter(caller, wc)) {
            throw new WorkCenterNotAllowedException();
        }
        return wc;
    }

    /** The text rules and the save. Private: the only way in is through a checked method. */
    private Equipment create(Business business, WorkCenter workCenter, EquipmentInput input) {
        String name = NameRules.normalize(input.name(), "Equipment name");
        String code = NameRules.normalize(input.equipmentCode(), "Equipment code");
        String manufacturer = NameRules.normalizeOptional(input.manufacturer(), "Manufacturer");
        String model = NameRules.normalizeOptional(input.model(), "Model");
        String serial = NameRules.normalizeOptional(input.serialNumber(), "Serial number");

        // Names may repeat (identical machines in different bays); only the code must be unique.
        if (equipment.existsByBusinessAndCodeKey(business, NameRules.key(code))) {
            throw duplicateCode(code);
        }
        try {
            return equipment.saveAndFlush(
                    new Equipment(business, workCenter, name, code, manufacturer, model, serial));
        } catch (DataIntegrityViolationException e) {
            // Two requests racing past the checks above: the database is the final guard.
            throw translate(e, code);
        }
    }

    /**
     * Works out WHICH database rule was broken from the constraint name in the error, instead
     * of assuming every integrity error is a duplicate. Anything unrecognised is rethrown
     * unchanged so a real bug is not hidden behind a "duplicate" message.
     */
    static RuntimeException translate(DataIntegrityViolationException e, String code) {
        return ConstraintErrors.violates(e, Equipment.UK_CODE) ? duplicateCode(code) : e;
    }

    private static DuplicateNameException duplicateCode(String code) {
        return new DuplicateNameException("Equipment code \"" + code + "\" is already in use.");
    }
}
