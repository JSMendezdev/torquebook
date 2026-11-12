package com.torquebook.org;

import com.torquebook.domain.Business;
import com.torquebook.domain.Department;
import com.torquebook.domain.DepartmentRepository;
import com.torquebook.domain.WorkCenter;
import com.torquebook.domain.WorkCenterRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates departments and work centers, applying the name rules before touching the database. */
@Service
public class OrgService {

    private final DepartmentRepository departments;
    private final WorkCenterRepository workCenters;

    public OrgService(DepartmentRepository departments, WorkCenterRepository workCenters) {
        this.departments = departments;
        this.workCenters = workCenters;
    }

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
