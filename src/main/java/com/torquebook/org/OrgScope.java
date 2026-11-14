package com.torquebook.org;

import static com.torquebook.security.Permission.VIEW_DEPARTMENT;
import static com.torquebook.security.Permission.VIEW_ORG_WIDE;
import static com.torquebook.security.Permission.VIEW_WORK_CENTER;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Department;
import com.torquebook.domain.DepartmentRepository;
import com.torquebook.domain.Option;
import com.torquebook.domain.WorkCenter;
import com.torquebook.domain.WorkCenterRepository;
import com.torquebook.security.Permission;
import com.torquebook.security.RolePermissions;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

/**
 * The SCOPE half of authorization for the org structure. RolePermissions says what a role may
 * do; this says where. Widest permission wins: org-wide, then own department, then own work
 * center. A user without the assignment their scope needs (e.g. a manager with no department)
 * sees nothing, never everything. Everything is also limited to the user's own business.
 *
 * Lists are answered by the database: this class picks the query for the user's scope level,
 * and the query returns one page. Nothing is loaded and then filtered in Java.
 *
 * Later features (equipment, tasks, assignment, completion) should call canAccessDepartment /
 * canAccessWorkCenter instead of re-deriving scope.
 */
@Service
public class OrgScope {

    private static final Sort BY_NAME = Sort.by("nameKey", "id");
    private static final Sort BY_USERNAME = Sort.by("username");

    private final DepartmentRepository departments;
    private final WorkCenterRepository workCenters;
    private final AppUserRepository users;

    public OrgScope(DepartmentRepository departments, WorkCenterRepository workCenters,
                    AppUserRepository users) {
        this.departments = departments;
        this.workCenters = workCenters;
        this.users = users;
    }

    // ---- yes/no checks for a single record ----

    public boolean canAccessDepartment(AppUser user, Department d) {
        if (d == null || !sameBusiness(user, d.getBusiness().getId())) return false;
        if (has(user, VIEW_ORG_WIDE)) return true;
        if (has(user, VIEW_DEPARTMENT)) {
            return user.getDepartment() != null && user.getDepartment().getId().equals(d.getId());
        }
        return false; // a work-center-only role does not see whole departments
    }

    public boolean canAccessWorkCenter(AppUser user, WorkCenter w) {
        if (w == null || !sameBusiness(user, w.getBusiness().getId())) return false;
        if (has(user, VIEW_ORG_WIDE)) return true;
        if (has(user, VIEW_DEPARTMENT)) {
            return user.getDepartment() != null
                    && user.getDepartment().getId().equals(w.getDepartment().getId());
        }
        if (has(user, VIEW_WORK_CENTER)) {
            return user.getWorkCenter() != null && user.getWorkCenter().getId().equals(w.getId());
        }
        return false;
    }

    /** May this viewer see this person at all? Same rules as the People list, for one user. */
    public boolean canAccessUser(AppUser viewer, AppUser other) {
        if (other == null || !sameBusiness(viewer, other.getBusiness().getId())) return false;
        if (has(viewer, VIEW_ORG_WIDE)) return true;
        if (has(viewer, VIEW_DEPARTMENT)) {
            return viewer.getDepartment() != null && other.getDepartment() != null
                    && viewer.getDepartment().getId().equals(other.getDepartment().getId());
        }
        if (has(viewer, VIEW_WORK_CENTER)) {
            return viewer.getWorkCenter() != null && other.getWorkCenter() != null
                    && viewer.getWorkCenter().getId().equals(other.getWorkCenter().getId());
        }
        return false;
    }

    // ---- one page of what the user may see, optionally narrowed by a search ----

    public Page<Department> departmentsVisibleTo(AppUser user, String search, int page) {
        String pattern = SearchText.containsPattern(search);
        Pageable p = Paging.page(page, BY_NAME);
        if (has(user, VIEW_ORG_WIDE)) {
            return departments.searchInBusiness(user.getBusiness(), pattern, p);
        }
        if (has(user, VIEW_DEPARTMENT) && user.getDepartment() != null) {
            return departments.searchOne(user.getBusiness(), user.getDepartment().getId(), pattern, p);
        }
        return Page.empty(p);
    }

    public Page<WorkCenter> workCentersVisibleTo(AppUser user, String search, int page) {
        String pattern = SearchText.containsPattern(search);
        Pageable p = Paging.page(page, BY_NAME);
        if (has(user, VIEW_ORG_WIDE)) {
            return workCenters.searchInBusiness(user.getBusiness(), pattern, p);
        }
        if (has(user, VIEW_DEPARTMENT)) {
            return user.getDepartment() == null ? Page.empty(p)
                    : workCenters.searchInDepartment(user.getBusiness(), user.getDepartment(), pattern, p);
        }
        if (has(user, VIEW_WORK_CENTER) && user.getWorkCenter() != null) {
            return workCenters.searchOne(user.getBusiness(), user.getWorkCenter().getId(), pattern, p);
        }
        return Page.empty(p);
    }

    /** People whose department or work center is inside the viewer's scope. */
    public Page<AppUser> usersVisibleTo(AppUser viewer, String search, int page) {
        String pattern = SearchText.containsPattern(search);
        Pageable p = Paging.page(page, BY_USERNAME);
        if (has(viewer, VIEW_ORG_WIDE)) {
            return users.searchInBusiness(viewer.getBusiness(), pattern, p);
        }
        if (has(viewer, VIEW_DEPARTMENT)) {
            return viewer.getDepartment() == null ? Page.empty(p)
                    : users.searchInDepartment(viewer.getBusiness(), viewer.getDepartment(), pattern, p);
        }
        if (has(viewer, VIEW_WORK_CENTER) && viewer.getWorkCenter() != null) {
            return users.searchInWorkCenter(viewer.getBusiness(), viewer.getWorkCenter(), pattern, p);
        }
        return Page.empty(p);
    }

    /**
     * Department choices for the "create work center" form: id and name only, at most
     * Paging.DROPDOWN_LIMIT. Only an org-wide user creates work centers, so only they get any.
     */
    public List<Option> departmentOptionsFor(AppUser user) {
        return has(user, VIEW_ORG_WIDE)
                ? departments.options(user.getBusiness(), Paging.dropdown())
                : List.of();
    }

    /**
     * Work center choices for the equipment forms: only work centers inside the user's scope,
     * id and name only, at most Paging.DROPDOWN_LIMIT. The dropdown is a convenience; the id
     * that comes back is checked again with canAccessWorkCenter.
     */
    public List<Option> workCenterOptionsFor(AppUser user) {
        if (has(user, VIEW_ORG_WIDE)) {
            return workCenters.optionsInBusiness(user.getBusiness(), Paging.dropdown());
        }
        if (has(user, VIEW_DEPARTMENT) && user.getDepartment() != null) {
            return workCenters.optionsInDepartment(user.getBusiness(), user.getDepartment(), Paging.dropdown());
        }
        return List.of();
    }

    private static boolean has(AppUser user, Permission permission) {
        return RolePermissions.has(user.getRole(), permission);
    }

    private static boolean sameBusiness(AppUser user, Long businessId) {
        return user.getBusiness().getId().equals(businessId);
    }
}
