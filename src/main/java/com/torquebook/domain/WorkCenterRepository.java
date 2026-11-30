package com.torquebook.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Bounded lists only; see DepartmentRepository. One query per scope level. */
public interface WorkCenterRepository extends JpaRepository<WorkCenter, Long> {

    /** One work center, only if it belongs to this business (tenant isolation in the query). */
    Optional<WorkCenter> findByIdAndBusiness(Long id, Business business);


    boolean existsByBusinessAndNameKey(Business business, String nameKey);

    Optional<WorkCenter> findByBusinessAndNameKey(Business business, String nameKey);

    /** Dropdown choices (id and "Name (Department)" only), capped by the Pageable. */
    @Query("select new com.torquebook.domain.Option(w.id, concat(w.name, ' (', w.department.name, ')'))"
            + " from WorkCenter w where w.business = :business order by w.nameKey, w.id")
    List<Option> optionsInBusiness(@Param("business") Business business, Pageable limit);

    @Query("select new com.torquebook.domain.Option(w.id, concat(w.name, ' (', w.department.name, ')'))"
            + " from WorkCenter w where w.business = :business and w.department = :department"
            + " order by w.nameKey, w.id")
    List<Option> optionsInDepartment(@Param("business") Business business,
                                     @Param("department") Department department, Pageable limit);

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
