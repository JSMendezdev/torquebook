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
import java.time.Instant;
import java.util.List;
import org.hibernate.annotations.Immutable;

/**
 * Step 12: a copy of a task card as it was BEFORE a revision replaced it. One row per
 * superseded revision. It is written once and never changed (no setters, Immutable), so
 * the instructions a past completion record was done under can always be read again.
 *
 * The steps are kept as one text, one step per line, in order. A step can never contain a
 * line break (it is typed on one line of the form), so splitting on line breaks is safe.
 */
@Entity
@Immutable
@Table(name = "task_card_revision",
        uniqueConstraints = @UniqueConstraint(name = TaskCardRevision.UK_REVISION, columnNames = {"task_card_id", "revision"}),
        indexes = @Index(name = "idx_task_card_revision_business", columnList = "business_id"))
public class TaskCardRevision {

    public static final String UK_REVISION = "uk_task_card_revision";

    /** Room for the most steps a card may have, at their longest, plus the line breaks. */
    public static final int STEPS_TEXT_LENGTH = 30_000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "business_id", nullable = false, updatable = false)
    private Business business;

    @ManyToOne(optional = false)
    @JoinColumn(name = "task_card_id", nullable = false, updatable = false)
    private TaskCard taskCard;

    @Column(nullable = false, updatable = false)
    private int revision;

    @Column(nullable = false, length = 100, updatable = false)
    private String title;

    @Column(name = "applies_to", length = 100, updatable = false)
    private String appliesTo;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR) // plain text in every database, so one set of SQL scripts fits H2 and PostgreSQL
    @Column(nullable = false, length = 20, updatable = false)
    private Frequency frequency;

    @Column(name = "estimated_minutes", nullable = false, updatable = false)
    private int estimatedMinutes;

    @Column(length = 1000, updatable = false)
    private String tools;

    @Column(length = 1000, updatable = false)
    private String materials;

    @Column(length = 1000, updatable = false)
    private String safety;

    @Column(name = "steps_text", nullable = false, length = STEPS_TEXT_LENGTH, updatable = false)
    private String stepsText;

    /** Who replaced this revision with the next one, and when. */
    @ManyToOne(optional = false)
    @JoinColumn(name = "replaced_by_user_id", nullable = false, updatable = false)
    private AppUser replacedBy;

    @Column(name = "replaced_at", nullable = false, updatable = false)
    private Instant replacedAt;

    protected TaskCardRevision() {}

    /** Copies the card exactly as it is now. Call it BEFORE the card is changed. */
    public TaskCardRevision(TaskCard card, AppUser replacedBy, Instant replacedAt) {
        this.business = card.getBusiness();
        this.taskCard = card;
        this.revision = card.getRevision();
        this.title = card.getTitle();
        this.appliesTo = card.getAppliesTo();
        this.frequency = card.getFrequency();
        this.estimatedMinutes = card.getEstimatedMinutes();
        this.tools = card.getTools();
        this.materials = card.getMaterials();
        this.safety = card.getSafety();
        this.stepsText = String.join("\n", card.getSteps().stream().map(TaskCardStep::getInstruction).toList());
        this.replacedBy = replacedBy;
        this.replacedAt = replacedAt;
    }

    public Long getId() { return id; }
    public int getRevision() { return revision; }
    public String getTitle() { return title; }
    public String getAppliesTo() { return appliesTo; }
    public Frequency getFrequency() { return frequency; }
    public int getEstimatedMinutes() { return estimatedMinutes; }
    public String getTools() { return tools; }
    public String getMaterials() { return materials; }
    public String getSafety() { return safety; }
    public List<String> getSteps() { return List.of(stepsText.split("\n")); }
    public AppUser getReplacedBy() { return replacedBy; }
    public Instant getReplacedAt() { return replacedAt; }
}
