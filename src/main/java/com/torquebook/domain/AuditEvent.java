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
import java.time.Instant;
import org.hibernate.annotations.Immutable;

/**
 * Step 14: one line of the audit log: who did what, and when. Written once and never changed
 * (no setters, Immutable, and the repository has no delete method).
 *
 * The username is stored as plain text, not as a link to the account, so a line still reads
 * correctly whatever happens to the account later. A line never contains a password.
 */
@Entity
@Immutable
@Table(name = "audit_event",
        indexes = @Index(name = "idx_audit_business_time", columnList = "business_id, occurred_at"))
public class AuditEvent {

    public static final int DETAIL_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "business_id", nullable = false, updatable = false)
    private Business business;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "actor_username", nullable = false, length = 100, updatable = false)
    private String actorUsername;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR) // plain text in every database, so one set of SQL scripts fits H2 and PostgreSQL
    @Column(nullable = false, length = 40, updatable = false)
    private AuditAction action;

    @Column(nullable = false, length = DETAIL_LENGTH, updatable = false)
    private String detail;

    protected AuditEvent() {}

    public AuditEvent(Business business, Instant occurredAt, String actorUsername, AuditAction action, String detail) {
        this.business = business;
        this.occurredAt = occurredAt;
        this.actorUsername = actorUsername;
        this.action = action;
        this.detail = detail;
    }

    public Long getId() { return id; }
    public Instant getOccurredAt() { return occurredAt; }
    public String getActorUsername() { return actorUsername; }
    public AuditAction getAction() { return action; }
    public String getDetail() { return detail; }
}
