package com.torquebook.domain;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Bounded lists only; see DepartmentRepository. One query per scope level. */
public interface WorkCenterRepository extends JpaRepository<WorkCenter, Long> {

    boolean existsByBusinessAndNameKey(Business business, String nameKey);

    Optional<WorkCenter> findByBusinessAndNameKey(Business business, String nameKey);

    // @EntityGraph: fetch each row's department in the same query instead of one query per row.
    @EntityGraph(attributePaths = "department")
    @Query("select w from WorkCenter w where w.business = :business"
            + " and w.nameKey like :pattern escape '!'")
    Page<WorkCenter> searchInBusiness(@Param("business") Business business,
                                      @Param("pattern") String pattern, Pageable pageable);

    @EntityGraph(attributePaths = "department")
    @Query("select w from WorkCenter w where w.business = :business and w.department = :department"
            + " and w.nameKey like :pattern escape '!'")
    Page<WorkCenter> searchInDepartment(@Param("business") Business business,
                                        @Param("department") Department department,
                                        @Param("pattern") String pattern, Pageable pageable);

    @EntityGraph(attributePaths = "department")
    @Query("select w from WorkCenter w where w.business = :business and w.id = :id"
            + " and w.nameKey like :pattern escape '!'")
    Page<WorkCenter> searchOne(@Param("business") Business business, @Param("id") Long id,
                               @Param("pattern") String pattern, Pageable pageable);
}
