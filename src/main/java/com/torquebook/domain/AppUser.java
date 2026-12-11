package com.torquebook.domain;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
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
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.Check;

/**
 * A person who can log in. The role is stored here, in the database, so the backend
 * decides what a user may do; nothing is trusted from the browser.
 * Department and work center say where the user works; they are the basis of scope checks.
 *
 * Usernames are stored trimmed and in lower case, and are unique across the whole installation
 * (the login form has no "which business" box). The rules are enforced in UserAccountService
 * (friendly messages) AND here in the database (NOT NULL, max 100, CHECK, unique constraint).
 * Accounts are never deleted, only disabled, because history records point to them.
 */
@Entity
@Table(name = "app_user",
    uniqueConstraints = @UniqueConstraint(name = AppUser.UK_USERNAME, columnNames = "username"),
    indexes = {
    // H2 indexes every foreign key by itself; PostgreSQL does not, so they are declared here.
    @Index(name = "idx_app_user_business", columnList = "business_id"),
    @Index(name = "idx_app_user_department", columnList = "department_id"),
    @Index(name = "idx_app_user_work_center", columnList = "work_center_id")
})
@Check(constraints = "LENGTH(TRIM(username)) > 0 AND username = TRIM(username) AND username = LOWER(username)"
        + " AND LENGTH(TRIM(display_name)) > 0 AND display_name = TRIM(display_name)")
public class AppUser {

    public static final String UK_USERNAME = "uk_app_user_username";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private Business business;

    @Column(nullable = false, length = 100)
    private String username;

    /** BCrypt hash, never the plain password. */
    @Column(nullable = false)
    private String passwordHash;

    @Column(name = "display_name", nullable = false, length = 100)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR) // plain text in every database, so one set of SQL scripts fits H2 and PostgreSQL
    @Column(nullable = false, length = 30)
    private Role role;

    /** Null for the Administrator, who is org-wide. A null scope means "no access", never "all". */
    @ManyToOne
    private Department department;

    @ManyToOne
    private WorkCenter workCenter;

    private boolean enabled = true;

    /**
     * True while the password is one somebody else chose (a new account, or a reset by an
     * Administrator). The user is sent to the "change password" page until they pick their own.
     */
    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword = false;

    /**
     * Goes up by one at every password change. A login session remembers the number it saw at
     * login; when the two differ, the session was opened with an old password and is ended
     * (AccountStateInterceptor). This is how "change your password" also throws out anyone
     * who was already logged in with the old one.
     */
    @Column(name = "credentials_version", nullable = false)
    private int credentialsVersion = 0;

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
        place(department, workCenter);
    }

    /** Sets where the user works, refusing another business or a mismatched pair. */
    private void place(Department department, WorkCenter workCenter) {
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

    // ---- changes (Step 9, user management). The rules live in UserAccountService. ----

    public void changeProfile(String displayName, Role role, Department department, WorkCenter workCenter) {
        this.displayName = displayName;
        this.role = role;
        place(department, workCenter);
    }

    /** Stores a new BCrypt hash. mustChange says whether the user has to replace it at next login. */
    public void changePassword(String passwordHash, boolean mustChange) {
        this.passwordHash = passwordHash;
        this.mustChangePassword = mustChange;
        this.credentialsVersion++;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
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
    public boolean isMustChangePassword() { return mustChangePassword; }
    public int getCredentialsVersion() { return credentialsVersion; }
}
