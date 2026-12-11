package com.torquebook.org;

import com.torquebook.domain.AuditAction;
import com.torquebook.audit.AuditLog;
import com.torquebook.domain.AppUser;
import com.torquebook.domain.Business;
import com.torquebook.domain.Department;
import com.torquebook.domain.DepartmentRepository;
import com.torquebook.domain.WorkCenter;
import com.torquebook.domain.WorkCenterRepository;
import com.torquebook.security.Permission;
import com.torquebook.security.RolePermissions;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates departments and work centers, applying the name rules before touching the database.
 *
 * Two kinds of method (security review A1, 2026-11-29):
 *   - createDepartment(AppUser, ...) and createWorkCenter(AppUser, ...) are for requests from
 *     users. Like every other service, they check the caller's STORED role (and for a work
 *     center, that the department is in the caller's business and scope) themselves, so the
 *     check cannot be skipped and does not depend on the permissions copied into the session.
 *   - createDepartment(Business, ...) and createWorkCenter(Business, ...) do no caller check.
 *     They are for trusted code only: the demo seeder and tests. Controllers must not call them.
 */
@Service
public class OrgService {

    private final DepartmentRepository departments;
    private final WorkCenterRepository workCenters;
    private final OrgScope scope;
    private final AuditLog audit;

    public OrgService(DepartmentRepository departments, WorkCenterRepository workCenters, OrgScope scope,
                      AuditLog audit) {
        this.departments = departments;
        this.workCenters = workCenters;
        this.scope = scope;
        this.audit = audit;
    }

    /** A department in the caller's own business. Administrator only (CREATE_DEPARTMENT). */
    @Transactional
    public Department createDepartment(AppUser caller, String rawName) {
        requirePermission(caller, Permission.CREATE_DEPARTMENT);
        Department created = createDepartment(caller.getBusiness(), rawName);
        audit.record(caller, AuditAction.DEPARTMENT_CREATED, "Department \"" + created.getName() + "\".");
        return created;
    }

    /**
     * A work center in one of the caller's departments. Administrator only (CREATE_WORK_CENTER).
     * The department id came from the browser, so it is looked up WITHIN the caller's business
     * and must be in their scope; otherwise DepartmentNotAllowedException.
     */
    @Transactional
    public WorkCenter createWorkCenter(AppUser caller, Long departmentId, String rawName) {
        requirePermission(caller, Permission.CREATE_WORK_CENTER);
        Department department = departmentId == null ? null
                : departments.findByIdAndBusiness(departmentId, caller.getBusiness()).orElse(null);
        if (department == null || !scope.canAccessDepartment(caller, department)) {
            throw new DepartmentNotAllowedException();
        }
        WorkCenter created = createWorkCenter(caller.getBusiness(), department, rawName);
        audit.record(caller, AuditAction.WORK_CENTER_CREATED, "Work center \"" + created.getName()
                + "\" in department \"" + department.getName() + "\".");
        return created;
    }

    // ---------------- renaming ----------------

    /**
     * Renames a department of the caller's own business. Administrator only (the same people
     * who may create one). The same name rules apply as for a new department; the new name may
     * differ from the old one only in capital letters. Everything that points at the department
     * (work centers, people, history) points at its id, so it simply shows the new name.
     */
    @Transactional
    public Department renameDepartment(AppUser caller, Long id, String rawName) {
        requirePermission(caller, Permission.CREATE_DEPARTMENT);
        Department d = id == null ? null : departments.findByIdAndBusiness(id, caller.getBusiness()).orElse(null);
        if (d == null) {
            throw new DepartmentNotAllowedException();
        }
        String name = NameRules.normalize(rawName);
        String key = NameRules.key(name);
        if (name.equals(d.getName())) {
            throw new InvalidNameException("That is already its name.");
        }
        if (!key.equals(d.getNameKey()) && departments.existsByBusinessAndNameKey(caller.getBusiness(), key)) {
            throw duplicate("department", name);
        }
        String old = d.getName();
        d.rename(name);
        try {
            departments.saveAndFlush(d);
        } catch (DataIntegrityViolationException e) {
            throw translate(e, Department.UK_NAME, "department", name);
        }
        audit.record(caller, AuditAction.DEPARTMENT_RENAMED, "Department \"" + old + "\" is now \"" + name + "\".");
        return d;
    }

    /** Renames a work center of the caller's own business. Administrator only. Same rules as above. */
    @Transactional
    public WorkCenter renameWorkCenter(AppUser caller, Long id, String rawName) {
        requirePermission(caller, Permission.CREATE_WORK_CENTER);
        WorkCenter w = id == null ? null : workCenters.findByIdAndBusiness(id, caller.getBusiness()).orElse(null);
        if (w == null) {
            throw new InvalidNameException("That work center does not exist.");
        }
        String name = NameRules.normalize(rawName);
        String key = NameRules.key(name);
        if (name.equals(w.getName())) {
            throw new InvalidNameException("That is already its name.");
        }
        if (!key.equals(w.getNameKey()) && workCenters.existsByBusinessAndNameKey(caller.getBusiness(), key)) {
            throw duplicate("work center", name);
        }
        String old = w.getName();
        w.rename(name);
        try {
            workCenters.saveAndFlush(w);
        } catch (DataIntegrityViolationException e) {
            throw translate(e, WorkCenter.UK_NAME, "work center", name);
        }
        audit.record(caller, AuditAction.WORK_CENTER_RENAMED, "Work center \"" + old + "\" is now \"" + name + "\".");
        return w;
    }

    private static void requirePermission(AppUser caller, Permission permission) {
        if (!RolePermissions.has(caller.getRole(), permission)) {
            throw new AccessDeniedException("Role " + caller.getRole() + " may not " + permission.getLabel() + ".");
        }
    }

    /** Trusted callers only (seeder, tests): no caller check. See the class comment. */
    @Transactional
    public Department createDepartment(Business business, String rawName) {
        String name = NameRules.normalize(rawName);
        if (departments.existsByBusinessAndNameKey(business, NameRules.key(name))) {
            throw duplicate("department", name);
        }
        try {
            return departments.saveAndFlush(new Department(business, name));
        } catch (DataIntegrityViolationException e) {
            // Two requests racing: the database unique constraint is the final guard.
            throw translate(e, Department.UK_NAME, "department", name);
        }
    }

    /** Trusted callers only (seeder, tests): no caller check. See the class comment. */
    @Transactional
    public WorkCenter createWorkCenter(Business business, Department department, String rawName) {
        if (department == null || !department.getBusiness().getId().equals(business.getId())) {
            throw new IllegalArgumentException("Department does not belong to this business.");
        }
        String name = NameRules.normalize(rawName);
        if (workCenters.existsByBusinessAndNameKey(business, NameRules.key(name))) {
            throw duplicate("work center", name);
        }
        try {
            return workCenters.saveAndFlush(new WorkCenter(business, department, name));
        } catch (DataIntegrityViolationException e) {
            throw translate(e, WorkCenter.UK_NAME, "work center", name);
        }
    }

    /**
     * Says "duplicate" only when the unique-name constraint is what failed; any other database
     * error is returned unchanged so a real bug is not hidden behind a "duplicate" message.
     */
    static RuntimeException translate(DataIntegrityViolationException e, String constraint,
                                      String kind, String name) {
        return ConstraintErrors.violates(e, constraint) ? duplicate(kind, name) : e;
    }

    private static DuplicateNameException duplicate(String kind, String name) {
        return new DuplicateNameException("A " + kind + " named \"" + name + "\" already exists.");
    }
}
