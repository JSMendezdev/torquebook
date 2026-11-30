package com.torquebook.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Every list here is bounded: it takes a Pageable, so the database returns one page, never the
 * whole table. Scope (which rows the user may see) and search are part of the WHERE clause.
 * The search pattern is built by SearchText, which escapes % and _ with '!'.
 */
public interface DepartmentRepository extends JpaRepository<Department, Long> {

    boolean existsByBusinessAndNameKey(Business business, String nameKey);

    Optional<Department> findByBusinessAndNameKey(Business business, String nameKey);

    /** One department, only if it belongs to this business (tenant isolation in the query). */
    Optional<Department> findByIdAndBusiness(Long id, Business business);

    @Query("select d from Department d where d.business = :business"
            + " and d.nameKey like :pattern escape '!'")
    Page<Department> searchInBusiness(@Param("business") Business business,
                                      @Param("pattern") String pattern, Pageable pageable);

    @Query("select d from Department d where d.business = :business and d.id = :id"
            + " and d.nameKey like :pattern escape '!'")
    Page<Department> searchOne(@Param("business") Business business, @Param("id") Long id,
                               @Param("pattern") String pattern, Pageable pageable);

    /** Dropdown choices: id and name only, capped by the Pageable. */
    @Query("select new com.torquebook.domain.Option(d.id, d.name) from Department d"
            + " where d.business = :business order by d.nameKey, d.id")
    List<Option> options(@Param("business") Business business, Pageable limit);
}
