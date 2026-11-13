package com.torquebook.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.hibernate.annotations.Check;

/**
 * A maintenance task card: the reusable procedure (steps, tools, materials, safety). It is not
 * a scheduled job; that is MaintenanceTask (Step 5D).
 *
 * The card code is unique per business ignoring letter case (code_key). "revision" starts at 1
 * and must go up whenever the card's text changes, so old instructions are never silently
 * overwritten; completion records will store the revision they were done under (Step 7).
 * In the MVP the four seeded cards are fixed: there are no create or edit pages.
 */
@Entity
@Table(name = "task_card",
        uniqueConstraints = @UniqueConstraint(name = TaskCard.UK_CODE, columnNames = {"business_id", "code_key"}))
@Check(constraints = "LENGTH(TRIM(card_code)) > 0 AND card_code = TRIM(card_code)"
        + " AND LENGTH(TRIM(title)) > 0 AND title = TRIM(title)"
        + " AND estimated_minutes BETWEEN 1 AND 1440 AND revision >= 1"
        + " AND (applies_to IS NULL OR (LENGTH(TRIM(applies_to)) > 0 AND applies_to = TRIM(applies_to)))")
public class TaskCard {

    public static final String UK_CODE = "uk_task_card_business_code";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "business_id", nullable = false)
    private Business business;

    @Column(name = "card_code", nullable = false, length = 100)
    private String cardCode;

    @Column(name = "code_key", nullable = false, length = 200)
    private String codeKey;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(name = "applies_to", length = 100)
    private String appliesTo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Frequency frequency;

    @Column(name = "estimated_minutes", nullable = false)
    private int estimatedMinutes;

    @Column(length = 1000)
    private String tools;

    @Column(length = 1000)
    private String materials;

    @Column(length = 1000)
    private String safety;

    @Column(nullable = false)
    private int revision = 1;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TaskCardStatus status = TaskCardStatus.ACTIVE;

    // The steps belong to the card: saving the card saves them (cascade). They are loaded only
    // when asked for (lazy), so listing cards does not drag every step along.
    @OneToMany(mappedBy = "taskCard", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("stepNumber ASC")
    private List<TaskCardStep> steps = new ArrayList<>();

    protected TaskCard() {}

    public TaskCard(Business business, String cardCode, String title, String appliesTo,
                    Frequency frequency, int estimatedMinutes, String tools, String materials,
                    String safety) {
        this.business = business;
        this.cardCode = cardCode;
        this.codeKey = cardCode == null ? null : cardCode.toLowerCase(Locale.ROOT);
        this.title = title;
        this.appliesTo = appliesTo;
        this.frequency = frequency;
        this.estimatedMinutes = estimatedMinutes;
        this.tools = tools;
        this.materials = materials;
        this.safety = safety;
    }

    /** Adds the next step; numbering is 1, 2, 3... in the order steps are added. */
    public void addStep(String instruction) {
        steps.add(new TaskCardStep(this, steps.size() + 1, instruction));
    }

    public boolean isActive() { return status == TaskCardStatus.ACTIVE; }

    public Long getId() { return id; }
    public Business getBusiness() { return business; }
    public String getCardCode() { return cardCode; }
    public String getTitle() { return title; }
    public String getAppliesTo() { return appliesTo; }
    public Frequency getFrequency() { return frequency; }
    public int getEstimatedMinutes() { return estimatedMinutes; }
    public String getTools() { return tools; }
    public String getMaterials() { return materials; }
    public String getSafety() { return safety; }
    public int getRevision() { return revision; }
    public TaskCardStatus getStatus() { return status; }
    public List<TaskCardStep> getSteps() { return Collections.unmodifiableList(steps); }
}
