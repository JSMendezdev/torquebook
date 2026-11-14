package com.torquebook.domain;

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
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import org.hibernate.annotations.Check;

/**
 * One scheduled job: "do this task card on this machine by this date". Who may see it follows
 * the machine: the task's scope is the work center of its equipment.
 *
 * "At most one OPEN task per machine and card" is enforced by the database with open_slot:
 * while a task is OPEN it holds the text "equipmentId:cardId", and that column is unique.
 * When the task is completed or cancelled the slot is set to NULL, and a unique column allows
 * any number of NULLs, so finished tasks never block a new one. A CHECK keeps the two in step.
 *
 * "version" is for optimistic locking: if two people save the same task at the same moment,
 * the second save fails instead of silently overwriting the first.
 */
@Entity
@Table(name = "maintenance_task",
        uniqueConstraints = @UniqueConstraint(name = MaintenanceTask.UK_OPEN_SLOT, columnNames = "open_slot"),
        indexes = {
            @Index(name = "idx_task_business_status_due", columnList = "business_id, status, due_date"),
            @Index(name = "idx_task_equipment", columnList = "equipment_id"),
            @Index(name = "idx_task_card", columnList = "task_card_id")
        })
@Check(constraints = "(status = 'OPEN' AND open_slot IS NOT NULL) OR (status <> 'OPEN' AND open_slot IS NULL)")
public class MaintenanceTask {

    public static final String UK_OPEN_SLOT = "uk_maintenance_task_open_slot";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "business_id", nullable = false)
    private Business business;

    @ManyToOne(optional = false)
    @JoinColumn(name = "equipment_id", nullable = false)
    private Equipment equipment;

    @ManyToOne(optional = false)
    @JoinColumn(name = "task_card_id", nullable = false)
    private TaskCard taskCard;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TaskStatus status = TaskStatus.OPEN;

    @Column(name = "open_slot", length = 50)
    private String openSlot;

    @Column(name = "cancel_reason", length = 200)
    private String cancelReason;

    @ManyToOne(optional = false)
    @JoinColumn(name = "created_by_user_id", nullable = false)
    private AppUser createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Version
    private long version;

    protected MaintenanceTask() {}

    /** The equipment and the card must already be saved, because the slot is built from their ids. */
    public MaintenanceTask(Equipment equipment, TaskCard taskCard, LocalDate dueDate,
                           AppUser createdBy, Instant createdAt) {
        this.business = equipment.getBusiness();
        this.equipment = equipment;
        this.taskCard = taskCard;
        this.dueDate = dueDate;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.openSlot = slotFor(equipment, taskCard);
    }

    public static String slotFor(Equipment equipment, TaskCard taskCard) {
        return equipment.getId() + ":" + taskCard.getId();
    }

    /** Cancels an open task and frees its slot. */
    public void cancel(String reason) {
        if (status != TaskStatus.OPEN) {
            throw new IllegalStateException("Only an open task can be cancelled.");
        }
        this.status = TaskStatus.CANCELLED;
        this.openSlot = null;
        this.cancelReason = reason;
    }

    public boolean isOpen() { return status == TaskStatus.OPEN; }

    public boolean isOverdue(LocalDate today) { return isOpen() && dueDate.isBefore(today); }

    public Long getId() { return id; }
    public Business getBusiness() { return business; }
    public Equipment getEquipment() { return equipment; }
    public TaskCard getTaskCard() { return taskCard; }
    public LocalDate getDueDate() { return dueDate; }
    public TaskStatus getStatus() { return status; }
    public String getCancelReason() { return cancelReason; }
    public AppUser getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
}
