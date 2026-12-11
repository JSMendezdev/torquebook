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
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.Locale;
import org.hibernate.annotations.Check;

/**
 * One machine, living in exactly one work center (its department is reached through the work
 * center, so it is not stored twice). Rules are enforced in EquipmentService AND here in the
 * database: NOT NULL, max 100, trimmed non-empty CHECKs, and the equipment CODE unique per
 * business ignoring letter case (via the lower-case code_key column).
 *
 * Names are NOT unique: a shop can own identical machines in different bays, and the code is
 * what tells them apart. name_key (the lower-case name) is kept for case-insensitive search
 * and sorting.
 *
 * Indexes: the code's unique constraint and idx_equipment_business_name both start with
 * business_id, so they serve "all equipment of this business" (the second one in name
 * order); work_center_id gets its own index because scope filters on it (H2 adds one for
 * every foreign key by itself, PostgreSQL does not).
 */
@Entity
@Table(name = "equipment",
        uniqueConstraints =
            @UniqueConstraint(name = Equipment.UK_CODE, columnNames = {"business_id", "code_key"}),
        indexes = {
            @Index(name = "idx_equipment_work_center", columnList = "work_center_id"),
            @Index(name = "idx_equipment_business_name", columnList = "business_id, name_key")
        })
@Check(constraints = "LENGTH(TRIM(name)) > 0 AND name = TRIM(name)"
        + " AND LENGTH(TRIM(equipment_code)) > 0 AND equipment_code = TRIM(equipment_code)"
        + " AND (manufacturer IS NULL OR (LENGTH(TRIM(manufacturer)) > 0 AND manufacturer = TRIM(manufacturer)))"
        + " AND (model IS NULL OR (LENGTH(TRIM(model)) > 0 AND model = TRIM(model)))"
        + " AND (serial_number IS NULL OR (LENGTH(TRIM(serial_number)) > 0 AND serial_number = TRIM(serial_number)))")
public class Equipment {

    public static final String UK_CODE = "uk_equipment_business_code";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "business_id", nullable = false)
    private Business business;

    @ManyToOne(optional = false)
    @JoinColumn(name = "work_center_id", nullable = false)
    private WorkCenter workCenter;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "name_key", nullable = false, length = 200)
    private String nameKey;

    @Column(name = "equipment_code", nullable = false, length = 100)
    private String equipmentCode;

    @Column(name = "code_key", nullable = false, length = 200)
    private String codeKey;

    @Column(length = 100)
    private String manufacturer;

    @Column(length = 100)
    private String model;

    @Column(name = "serial_number", length = 100)
    private String serialNumber;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR) // plain text in every database, so one set of SQL scripts fits H2 and PostgreSQL
    @Column(nullable = false, length = 20)
    private EquipmentStatus status = EquipmentStatus.ACTIVE;

    protected Equipment() {}

    public Equipment(Business business, WorkCenter workCenter, String name, String equipmentCode,
                     String manufacturer, String model, String serialNumber) {
        this.business = business;
        this.workCenter = workCenter;
        this.name = name;
        this.nameKey = lower(name);
        this.equipmentCode = equipmentCode;
        this.codeKey = lower(equipmentCode);
        this.manufacturer = manufacturer;
        this.model = model;
        this.serialNumber = serialNumber;
    }

    private static String lower(String s) {
        return s == null ? null : s.toLowerCase(Locale.ROOT);
    }

    /**
     * Replaces the editable details. Retired equipment is locked: this is checked here, in the
     * entity itself, so no service can change a retired machine by mistake. RETIRED cannot be
     * set through an edit; use retire().
     */
    public void applyEdit(WorkCenter workCenter, String name, String equipmentCode,
                          String manufacturer, String model, String serialNumber,
                          EquipmentStatus status) {
        if (this.status == EquipmentStatus.RETIRED) {
            throw new IllegalStateException("Retired equipment cannot be changed.");
        }
        if (status == EquipmentStatus.RETIRED) {
            throw new IllegalArgumentException("Use retire() to retire equipment.");
        }
        this.workCenter = workCenter;
        this.name = name;
        this.nameKey = lower(name);
        this.equipmentCode = equipmentCode;
        this.codeKey = lower(equipmentCode);
        this.manufacturer = manufacturer;
        this.model = model;
        this.serialNumber = serialNumber;
        this.status = status;
    }

    /** Retired is final: there is no method that sets a retired machine back to another status. */
    public void retire() {
        this.status = EquipmentStatus.RETIRED;
    }

    public boolean isRetired() { return status == EquipmentStatus.RETIRED; }

    public Long getId() { return id; }
    public Business getBusiness() { return business; }
    public WorkCenter getWorkCenter() { return workCenter; }
    public String getName() { return name; }
    public String getEquipmentCode() { return equipmentCode; }
    public String getManufacturer() { return manufacturer; }
    public String getModel() { return model; }
    public String getSerialNumber() { return serialNumber; }
    public EquipmentStatus getStatus() { return status; }
}
