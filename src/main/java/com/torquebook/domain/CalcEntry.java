package com.torquebook.domain;

import com.torquebook.calc.AngleMode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One line of a person's calculator history: what they typed and the answer. Written once and
 * never changed (no setters, Immutable). The result is stored as the text that was shown, so
 * the history always repeats exactly what the person saw.
 */
@Entity
@Immutable
@Table(name = "calc_entry",
        indexes = @Index(name = "idx_calc_entry_user_time", columnList = "user_id, created_at"))
public class CalcEntry {

    public static final int EXPRESSION_LENGTH = 200;
    public static final int RESULT_LENGTH = 120;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // LAZY: the page never reads the business or the user of an entry, so they are not loaded.
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "business_id", nullable = false, updatable = false)
    private Business business;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private AppUser user;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR) // plain text in every database, so one set of SQL scripts fits H2 and PostgreSQL
    @Column(nullable = false, length = 20, updatable = false)
    private CalcKind kind;

    /** Radians or degrees for an expression line; null for a torque line, which has no angles. */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "angle_mode", length = 10, updatable = false)
    private AngleMode angleMode;

    @Column(nullable = false, length = EXPRESSION_LENGTH, updatable = false)
    private String expression;

    @Column(nullable = false, length = RESULT_LENGTH, updatable = false)
    private String result;

    protected CalcEntry() {}

    /** A line of the expression calculator. */
    public CalcEntry(AppUser user, Instant createdAt, AngleMode angleMode, String expression, String result) {
        this(user, createdAt, CalcKind.EXPRESSION, angleMode, expression, result);
    }

    /** A line of a workshop torque calculator: the formula with its numbers, and the result. */
    public static CalcEntry torque(AppUser user, Instant createdAt, String formulaWithNumbers, String result) {
        return new CalcEntry(user, createdAt, CalcKind.TORQUE, null, formulaWithNumbers, result);
    }

    private CalcEntry(AppUser user, Instant createdAt, CalcKind kind, AngleMode angleMode,
                      String expression, String result) {
        this.kind = kind;
        this.business = user.getBusiness();
        this.user = user;
        this.createdAt = createdAt;
        this.angleMode = angleMode;
        this.expression = expression;
        this.result = result;
    }

    public Long getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public CalcKind getKind() { return kind; }
    public AngleMode getAngleMode() { return angleMode; }
    public String getExpression() { return expression; }
    public String getResult() { return result; }
}
