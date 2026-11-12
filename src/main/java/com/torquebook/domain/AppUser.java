package com.torquebook.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A person who can log in. The role is stored here, in the database, so the backend
 * decides what a user may do; nothing is trusted from the browser.
 * Department and work center say where the user works; they are the basis of scope checks.
 */
@Entity
@Table(name = "app_user", indexes = {
    // H2 indexes every foreign key by itself; PostgreSQL does not, so they are declared here.
    @Index(name = "idx_app_user_business", columnList = "business_id"),
    @Index(name = "idx_app_user_department", columnList = "department_id"),
    @Index(name = "idx_app_user_work_center", columnList = "work_center_id")
})
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private Business business;

    @Column(nullable = false, unique = true)
    private String username;

    /** BCrypt hash, never the plain password. */
    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    /** Null for the Administrator, who is org-wide. A null scope means "no access", never "all". */
    @ManyToOne
    private Department department;

    @ManyToOne
    private WorkCenter workCenter;

    private boolean enabled = true;

    protected AppUser() {}

    public AppUser(Business business, String username, String passwordHash,
                   String displayName, Role role) {
        this.business = business;
        this.username = username;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.role = role;
    }

    /** Same, but assigned to a department and/or work center of the same business. */
    public AppUser(Business business, String username, String passwordHash,
                   String displayName, Role role, Department department, WorkCenter workCenter) {
        this(business, username, passwordHash, displayName, role);
        if (department != null && !sameBusiness(business, department.getBusiness())) {
            throw new IllegalArgumentException("Department belongs to a different business.");
        }
        if (workCenter != null) {
            if (!sameBusiness(business, workCenter.getBusiness())) {
                throw new IllegalArgumentException("Work center belongs to a different business.");
            }
            if (department != null
                    && !department.getId().equals(workCenter.getDepartment().getId())) {
                throw new IllegalArgumentException("Work center is not in the user's department.");
            }
        }
        this.department = department;
        this.workCenter = workCenter;
    }

    private static boolean sameBusiness(Business x, Business y) {
        return x.getId().equals(y.getId());
    }

    public Long getId() { return id; }
    public Business getBusiness() { return business; }
    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
    public String getDisplayName() { return displayName; }
    public Role getRole() { return role; }
    public Department getDepartment() { return department; }
    public WorkCenter getWorkCenter() { return workCenter; }
    public boolean isEnabled() { return enabled; }
}
