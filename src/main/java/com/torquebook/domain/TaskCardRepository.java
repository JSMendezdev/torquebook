package com.torquebook.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Task cards are visible to every user of a business, so the only scope is the business.
 * Lists are bounded (Pageable); the search pattern comes from SearchText.
 */
public interface TaskCardRepository extends JpaRepository<TaskCard, Long> {

    boolean existsByBusinessAndCodeKey(Business business, String codeKey);

    Optional<TaskCard> findByBusinessAndCodeKey(Business business, String codeKey);

    /** One card by id, only inside the given business (no steps loaded). */
    Optional<TaskCard> findByIdAndBusiness(Long id, Business business);

    /** One card with its steps, fetched in the same query. */
    @EntityGraph(attributePaths = "steps")
    @Query("select c from TaskCard c where c.id = :id and c.business = :business")
    Optional<TaskCard> findWithSteps(@Param("id") Long id, @Param("business") Business business);

    @Query("select c from TaskCard c where c.business = :business"
            + " and (c.codeKey like :pattern escape '!' or lower(c.title) like :pattern escape '!')")
    Page<TaskCard> searchInBusiness(@Param("business") Business business,
                                    @Param("pattern") String pattern, Pageable pageable);

    /** Dropdown choices for scheduling: ACTIVE cards, id and "CODE - Title" only, capped. */
    @Query("select new com.torquebook.domain.Option(c.id, concat(c.cardCode, ' - ', c.title))"
            + " from TaskCard c where c.business = :business"
            + " and c.status = com.torquebook.domain.TaskCardStatus.ACTIVE order by c.codeKey, c.id")
    List<Option> activeOptions(@Param("business") Business business, Pageable limit);
}
