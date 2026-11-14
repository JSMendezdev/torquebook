package com.torquebook.domain;

import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Bounded lists only: every list takes a Pageable, and scope, search and the status filter are
 * part of the WHERE clause. One query per scope level (business, department, work center).
 * Search matches the lower-case name or code; the pattern comes from SearchText.
 */
public interface EquipmentRepository extends JpaRepository<Equipment, Long> {

    boolean existsByBusinessAndCodeKey(Business business, String codeKey);

    Optional<Equipment> findByBusinessAndCodeKey(Business business, String codeKey);

    /** Is this code used by a DIFFERENT machine of the business? (For edits.) */
    boolean existsByBusinessAndCodeKeyAndIdNot(Business business, String codeKey, Long id);

    /** One machine by id, but only inside the given business. */
    @EntityGraph(attributePaths = {"workCenter", "workCenter.department"})
    Optional<Equipment> findByIdAndBusiness(Long id, Business business);

    String MATCHES = " and e.status in :statuses"
            + " and (e.nameKey like :pattern escape '!' or e.codeKey like :pattern escape '!')";

    // Fetch each row's work center and department in the same query, not one query per row.
    @EntityGraph(attributePaths = {"workCenter", "workCenter.department"})
    @Query("select e from Equipment e where e.business = :business" + MATCHES)
    Page<Equipment> searchInBusiness(@Param("business") Business business,
                                     @Param("statuses") Collection<EquipmentStatus> statuses,
                                     @Param("pattern") String pattern, Pageable pageable);

    @EntityGraph(attributePaths = {"workCenter", "workCenter.department"})
    @Query("select e from Equipment e where e.business = :business"
            + " and e.workCenter.department = :department" + MATCHES)
    Page<Equipment> searchInDepartment(@Param("business") Business business,
                                       @Param("department") Department department,
                                       @Param("statuses") Collection<EquipmentStatus> statuses,
                                       @Param("pattern") String pattern, Pageable pageable);

    @EntityGraph(attributePaths = {"workCenter", "workCenter.department"})
    @Query("select e from Equipment e where e.business = :business"
            + " and e.workCenter = :workCenter" + MATCHES)
    Page<Equipment> searchInWorkCenter(@Param("business") Business business,
                                       @Param("workCenter") WorkCenter workCenter,
                                       @Param("statuses") Collection<EquipmentStatus> statuses,
                                       @Param("pattern") String pattern, Pageable pageable);

    /**
     * The equipment a person may see only through their work: machines that have an OPEN
     * maintenance task assigned to that person. (A Technician's equipment list.)
     */
    @EntityGraph(attributePaths = {"workCenter", "workCenter.department"})
    @Query("select e from Equipment e where e.business = :business"
            + " and exists (select 1 from MaintenanceTask t where t.equipment = e and t.assignedTo = :user"
            + " and t.status = com.torquebook.domain.TaskStatus.OPEN)" + MATCHES)
    Page<Equipment> searchAssignedTo(@Param("business") Business business,
                                     @Param("user") AppUser user,
                                     @Param("statuses") Collection<EquipmentStatus> statuses,
                                     @Param("pattern") String pattern, Pageable pageable);
}
