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
import org.hibernate.annotations.Check;

/** One numbered instruction of a task card. (task_card_id, step_number) is unique. */
@Entity
@Table(name = "task_card_step",
        uniqueConstraints = @UniqueConstraint(name = "uk_task_card_step_number",
                columnNames = {"task_card_id", "step_number"}))
@Check(constraints = "step_number >= 1 AND LENGTH(TRIM(instruction)) > 0 AND instruction = TRIM(instruction)")
public class TaskCardStep {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "task_card_id", nullable = false)
    private TaskCard taskCard;

    @Column(name = "step_number", nullable = false)
    private int stepNumber;

    @Column(nullable = false, length = 500)
    private String instruction;

    protected TaskCardStep() {}

    public TaskCardStep(TaskCard taskCard, int stepNumber, String instruction) {
        this.taskCard = taskCard;
        this.stepNumber = stepNumber;
        this.instruction = instruction;
    }

    /** Only TaskCard.revise changes a step, and only after the old text was copied to a TaskCardRevision. */
    void setInstruction(String instruction) {
        this.instruction = instruction;
    }

    public Long getId() { return id; }
    public int getStepNumber() { return stepNumber; }
    public String getInstruction() { return instruction; }
}
