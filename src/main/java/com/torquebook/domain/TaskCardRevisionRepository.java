package com.torquebook.domain;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;

/**
 * Earlier revisions of task cards can be added and read, and nothing else: like
 * MaintenanceRecordRepository this extends the bare Repository interface, so there is no
 * delete method to call by mistake.
 */
public interface TaskCardRevisionRepository extends Repository<TaskCardRevision, Long> {

    TaskCardRevision saveAndFlush(TaskCardRevision revision);

    long count();

    /** The earlier revisions of one card, bounded and sorted by the Pageable. */
    @EntityGraph(attributePaths = "replacedBy")
    Page<TaskCardRevision> findByTaskCardAndBusiness(TaskCard taskCard, Business business, Pageable pageable);

    Optional<TaskCardRevision> findByTaskCardAndBusinessAndRevision(TaskCard taskCard, Business business, int revision);
}
