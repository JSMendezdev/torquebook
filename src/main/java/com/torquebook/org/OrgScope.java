package com.torquebook.org;

import static com.torquebook.security.Permission.VIEW_DEPARTMENT;
import static com.torquebook.security.Permission.VIEW_ORG_WIDE;
import static com.torquebook.security.Permission.VIEW_WORK_CENTER;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Department;
import com.torquebook.domain.DepartmentRepository;
import com.torquebook.domain.WorkCenter;
import com.torquebook.domain.WorkCenterRepository;
import com.torquebook.security.RolePermissions;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * The SCOPE half of authorization for the org structure. RolePermissions says what a role may
 * do; this says where. Widest permission wins: org-wide, then own department, then own work
 * center. A user without the assignment their scope needs (e.g. a manager with no department)
 * sees nothing, never everything. Everything is also limited to the user's own business.
 *
 * Later features (equipment, tasks, assignment, completion) should call canAccessDepartment /
 * canAccessWorkCenter instead of re-deriving scope.
 */
@Service
public class OrgScope {

    private final DepartmentRepository departments;
    private final WorkCenterRepository workCenters;
    private final AppUserRepository users;

    public OrgScope(DepartmentRepository departments, WorkCenterRepository workCenters,
                    AppUserRepository users) {
        this.departments = departments;
        this.workCenters = workCenters;
        this.users = users;
    }

    public boolean canAccessDepartment(AppUser user, Department d) {
        if (d == null || !sameBusiness(user, d.getBusiness().getId())) return false;
        if (RolePermissions.has(user.getRole(), VIEW_ORG_WIDE)) return true;
        if (RolePermissions.has(user.getRole(), VIEW_DEPARTMENT)) {
            return user.getDepartment() != null && user.getDepartment().getId().equals(d.getId());
        }
        return false; // a work-center-only role does not see whole departments
    }

    public boolean canAccessWorkCenter(AppUser user, WorkCenter w) {
        if (w == null || !sameBusiness(user, w.getBusiness().getId())) return false;
        if (RolePermissions.has(user.getRole(), VIEW_ORG_WIDE)) return true;
        if (RolePermissions.has(user.getRole(), VIEW_DEPARTMENT)) {
            return user.getDepartment() != null
                    && user.getDepartment().getId().equals(w.getDepartment().getId());
        }
        if (RolePermissions.has(user.getRole(), VIEW_WORK_CENTER)) {
            return user.getWorkCenter() != null && user.getWorkCenter().getId().equals(w.getId());
        }
        return false;
    }

    public List<Department> departmentsVisibleTo(AppUser user) {
        return departments.findByBusinessOrderByName(user.getBusiness()).stream()
                .filter(d -> canAccessDepartment(user, d)).toList();
    }

    public List<WorkCenter> workCentersVisibleTo(AppUser user) {
        return workCenters.findByBusinessOrderByName(user.getBusiness()).stream()
                .filter(w -> canAccessWorkCenter(user, w)).toList();
    }

    /** People whose department or work center is inside the viewer's scope. */
    public List<AppUser> usersVisibleTo(AppUser viewer) {
        return users.findByBusinessOrderByUsername(viewer.getBusiness()).stream()
                .filter(u -> inScope(viewer, u)).toList();
    }

    private boolean inScope(AppUser viewer, AppUser other) {
        if (RolePermissions.has(viewer.getRole(), VIEW_ORG_WIDE)) return true;
        if (RolePermissions.has(viewer.getRole(), VIEW_DEPARTMENT)) {
            return viewer.getDepartment() != null && other.getDepartment() != null
                    && viewer.getDepartment().getId().equals(other.getDepartment().getId());
        }
        if (RolePermissions.has(viewer.getRole(), VIEW_WORK_CENTER)) {
            return viewer.getWorkCenter() != null && other.getWorkCenter() != null
                    && viewer.getWorkCenter().getId().equals(other.getWorkCenter().getId());
        }
        return false;
    }

    private static boolean sameBusiness(AppUser user, Long businessId) {
        return user.getBusiness().getId().equals(businessId);
    }
}
