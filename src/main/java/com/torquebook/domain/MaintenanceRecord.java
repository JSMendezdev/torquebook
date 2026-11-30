package com.torquebook.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import org.hibernate.annotations.Check;
import org.hibernate.annotations.Immutable;

/**
 * The record of one completed maintenance task: who did it, when, where, and to which
 * procedure. It is written once and never changed. It is kept in its own table, separate
 * from maintenance_task, so history can never be overwritten by a later change to the task.
 *
 * What makes it "write once":
 *   - there are no setters: every field is set in the constructor (like a class with only
 *     const members in C++);
 *   - Immutable tells Hibernate never to send an UPDATE for this table;
 *   - MaintenanceRecordRepository has no delete method.
 *
 * The card's code, title and revision are COPIED here. If the card is revised later, this
 * record still says which revision of the instructions was followed. The machine's code and
 * name are copied too (Step 8), so renaming the machine later does not rewrite its history.
 * The work center is kept as well: it is the work center where the work was done, even if the
 * machine moves later.
 *
 * The unique constraint on maintenance_task_id is the final guard against a double
 * submission: the database refuses a second record for the same task.
 */
@Entity
@Immutable
@Table(name = "maintenance_record",
        uniqueConstraints = @UniqueConstraint(name = MaintenanceRecord.UK_TASK, columnNames = "maintenance_task_id"),
        indexes = {
            @Index(name = "idx_record_business_completed", columnList = "business_id, completed_at"),
            @Index(name = "idx_record_work_center_completed", columnList = "work_center_id, completed_at"),
            @Index(name = "idx_record_equipment_completed", columnList = "equipment_id, completed_at"),
            @Index(name = "idx_record_completed_by", columnList = "completed_by_user_id, completed_at"),
            @Index(name = "idx_record_card", columnList = "task_card_id")
        })
@Check(constraints = "(notes IS NULL OR (LENGTH(TRIM(notes)) > 0 AND notes = TRIM(notes)))"
        + " AND LENGTH(TRIM(card_code)) > 0 AND LENGTH(TRIM(card_title)) > 0 AND card_revision >= 1"
        + " AND LENGTH(TRIM(equipment_code)) > 0 AND LENGTH(TRIM(equipment_name)) > 0")
public class MaintenanceRecord {

    public static final String UK_TASK = "uk_maintenance_record_task";
    public static final int NOTES_LENGTH = 2000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "business_id", nullable = false, updatable = false)
    private Business business;

    @ManyToOne(optional = false)
    @JoinColumn(name = "maintenance_task_id", nullable = false, updatable = false)
    private MaintenanceTask maintenanceTask;

    @ManyToOne(optional = false)
    @JoinColumn(name = "equipment_id", nullable = false, updatable = false)
    private Equipment equipment;

    @Column(name = "equipment_code", nullable = false, length = 100, updatable = false)
    private String equipmentCode;

    @Column(name = "equipment_name", nullable = false, length = 100, updatable = false)
    private String equipmentName;

    /** The work center the machine belonged to when the work was done. */
    @ManyToOne(optional = false)
    @JoinColumn(name = "work_center_id", nullable = false, updatable = false)
    private WorkCenter workCenter;

    @ManyToOne(optional = false)
    @JoinColumn(name = "task_card_id", nullable = false, updatable = false)
    private TaskCard taskCard;

    @Column(name = "card_code", nullable = false, length = 100, updatable = false)
    private String cardCode;

    @Column(name = "card_title", nullable = false, length = 100, updatable = false)
    private String cardTitle;

    @Column(name = "card_revision", nullable = false, updatable = false)
    private int cardRevision;

    @ManyToOne(optional = false)
    @JoinColumn(name = "completed_by_user_id", nullable = false, updatable = false)
    private AppUser completedBy;

    @Column(name = "completed_at", nullable = false, updatable = false)
    private Instant completedAt;

    @Column(length = NOTES_LENGTH, updatable = false)
    private String notes;

    protected MaintenanceRecord() {}

    /** Everything except who, when and the notes is copied from the task as it is right now. */
    public MaintenanceRecord(MaintenanceTask task, AppUser completedBy, Instant completedAt, String notes) {
        this.business = task.getBusiness();
        this.maintenanceTask = task;
        this.equipment = task.getEquipment();
        this.equipmentCode = task.getEquipment().getEquipmentCode();
        this.equipmentName = task.getEquipment().getName();
        this.workCenter = task.getEquipment().getWorkCenter();
        this.taskCard = task.getTaskCard();
        this.cardCode = task.getTaskCard().getCardCode();
        this.cardTitle = task.getTaskCard().getTitle();
        this.cardRevision = task.getTaskCard().getRevision();
        this.completedBy = completedBy;
        this.completedAt = completedAt;
        this.notes = notes;
    }

    public Long getId() { return id; }
    public Business getBusiness() { return business; }
    public MaintenanceTask getMaintenanceTask() { return maintenanceTask; }
    public Equipment getEquipment() { return equipment; }
    public String getEquipmentCode() { return equipmentCode; }
    public String getEquipmentName() { return equipmentName; }
    public WorkCenter getWorkCenter() { return workCenter; }
    public TaskCard getTaskCard() { return taskCard; }
    public String getCardCode() { return cardCode; }
    public String getCardTitle() { return cardTitle; }
    public int getCardRevision() { return cardRevision; }
    public AppUser getCompletedBy() { return completedBy; }
    public Instant getCompletedAt() { return completedAt; }
    public String getNotes() { return notes; }
}
