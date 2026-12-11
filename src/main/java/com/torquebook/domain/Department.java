package com.torquebook.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.Locale;
import org.hibernate.annotations.Check;

/**
 * A department of a business. Name rules are enforced in OrgService (friendly messages) AND
 * here in the database: NOT NULL, max 100, a trimmed non-empty CHECK, and one name per
 * business. The unique constraint uses name_key (the lower-case name) because a plain unique
 * constraint on name would treat "Garage" and "garage" as different.
 */
@Entity
@Table(name = "department",
        uniqueConstraints = @UniqueConstraint(name = Department.UK_NAME,
                columnNames = {"business_id", "name_key"}))
@Check(constraints = "LENGTH(TRIM(name)) > 0 AND name = TRIM(name)")
public class Department {

    public static final String UK_NAME = "uk_department_business_name";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "business_id", nullable = false)
    private Business business;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "name_key", nullable = false, length = 200)
    private String nameKey;

    protected Department() {}

    public Department(Business business, String name) {
        this.business = business;
        this.name = name;
        this.nameKey = name == null ? null : name.toLowerCase(Locale.ROOT);
    }

    /** The caller (OrgService) has already applied the name rules. The key follows the name. */
    public void rename(String name) {
        this.name = name;
        this.nameKey = name.toLowerCase(Locale.ROOT);
    }

    public Long getId() { return id; }
    public Business getBusiness() { return business; }
    public String getName() { return name; }
    public String getNameKey() { return nameKey; }
}
