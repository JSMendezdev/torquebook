package com.torquebook.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** The audit log can be added to and read, and nothing else: there is no update or delete method. */
public interface AuditEventRepository extends Repository<AuditEvent, Long> {

    AuditEvent save(AuditEvent event);

    long count();

    /** One page of one business's entries; action and pattern narrow it (null action = every kind). */
    @Query("select a from AuditEvent a where a.business = :business"
            + " and (:action is null or a.action = :action)"
            + " and (lower(a.actorUsername) like :pattern escape '!' or lower(a.detail) like :pattern escape '!')")
    Page<AuditEvent> search(@Param("business") Business business, @Param("action") AuditAction action,
                            @Param("pattern") String pattern, Pageable pageable);
}
