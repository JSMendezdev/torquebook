package com.torquebook.domain;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Completion records can be added and read, and nothing else.
 *
 * The other repositories extend JpaRepository, which brings save, delete and many more
 * methods along. This one extends the bare Repository interface and lists only the methods it
 * wants, so there is NO delete method to call by mistake. (Spring Data matches each method
 * here to its ready-made implementation by name and parameters.)
 *
 * Lists are bounded (Pageable) and scoped in the WHERE clause, newest first. Scope uses the
 * work center STORED ON THE RECORD (where the work was done), not the machine's current one.
 */
public interface MaintenanceRecordRepository extends Repository<MaintenanceRecord, Long> {

    MaintenanceRecord saveAndFlush(MaintenanceRecord record);

    long count();

    long countByMaintenanceTask(MaintenanceTask task);

    // The task page shows who completed the task and where, so both are fetched here: the
    // page is drawn after the database session has closed (see docs/ERRORS.md).
    @EntityGraph(attributePaths = {"completedBy", "workCenter", "workCenter.department"})
    Optional<MaintenanceRecord> findByMaintenanceTaskAndBusiness(MaintenanceTask task, Business business);

    // ---- maintenance history (Step 8): one query per scope level, newest first ----
    // The date range and the search are in the WHERE clause. Search matches the machine code
    // or name AS RECORDED, or the card code, ignoring letter case. equipmentId is optional
    // (Step 10): null means "every machine", a number narrows the list to that one machine.

    String HISTORY = " and r.completedAt >= :from and r.completedAt < :before"
            + " and (:equipmentId is null or r.equipment.id = :equipmentId)"
            + " and (lower(r.equipmentCode) like :pattern escape '!' or lower(r.equipmentName) like :pattern escape '!'"
            + " or lower(r.cardCode) like :pattern escape '!')";

    @EntityGraph(attributePaths = {"workCenter", "workCenter.department", "completedBy"})
    @Query("select r from MaintenanceRecord r where r.business = :business" + HISTORY)
    Page<MaintenanceRecord> historyInBusiness(@Param("business") Business business,
                                              @Param("from") Instant from, @Param("before") Instant before,
                                              @Param("equipmentId") Long equipmentId,
                                              @Param("pattern") String pattern, Pageable pageable);

    @EntityGraph(attributePaths = {"workCenter", "workCenter.department", "completedBy"})
    @Query("select r from MaintenanceRecord r where r.business = :business"
            + " and r.workCenter.department = :department" + HISTORY)
    Page<MaintenanceRecord> historyInDepartment(@Param("business") Business business,
                                                @Param("department") Department department,
                                                @Param("from") Instant from, @Param("before") Instant before,
                                                @Param("equipmentId") Long equipmentId,
                                                @Param("pattern") String pattern, Pageable pageable);

    @EntityGraph(attributePaths = {"workCenter", "workCenter.department", "completedBy"})
    @Query("select r from MaintenanceRecord r where r.business = :business"
            + " and r.workCenter = :workCenter" + HISTORY)
    Page<MaintenanceRecord> historyInWorkCenter(@Param("business") Business business,
                                                @Param("workCenter") WorkCenter workCenter,
                                                @Param("from") Instant from, @Param("before") Instant before,
                                                @Param("equipmentId") Long equipmentId,
                                                @Param("pattern") String pattern, Pageable pageable);

    @EntityGraph(attributePaths = {"workCenter", "workCenter.department", "completedBy"})
    @Query("select r from MaintenanceRecord r where r.business = :business"
            + " and r.completedBy = :user" + HISTORY)
    Page<MaintenanceRecord> historyCompletedBy(@Param("business") Business business,
                                               @Param("user") AppUser user,
                                               @Param("from") Instant from, @Param("before") Instant before,
                                               @Param("equipmentId") Long equipmentId,
                                               @Param("pattern") String pattern, Pageable pageable);

    /** One record of a business. Everything its page shows is fetched here (see docs/ERRORS.md). */
    @EntityGraph(attributePaths = {"workCenter", "workCenter.department", "completedBy", "maintenanceTask",
            "equipment", "taskCard"})
    Optional<MaintenanceRecord> findByIdAndBusiness(Long id, Business business);

    // ---- dashboard (Step 7) ----

    @EntityGraph(attributePaths = {"equipment", "workCenter", "completedBy"})
    @Query("select r from MaintenanceRecord r where r.business = :business")
    Page<MaintenanceRecord> recentInBusiness(@Param("business") Business business, Pageable pageable);

    @EntityGraph(attributePaths = {"equipment", "workCenter", "completedBy"})
    @Query("select r from MaintenanceRecord r where r.business = :business"
            + " and r.workCenter.department = :department")
    Page<MaintenanceRecord> recentInDepartment(@Param("business") Business business,
                                               @Param("department") Department department, Pageable pageable);

    @EntityGraph(attributePaths = {"equipment", "workCenter", "completedBy"})
    @Query("select r from MaintenanceRecord r where r.business = :business and r.workCenter = :workCenter")
    Page<MaintenanceRecord> recentInWorkCenter(@Param("business") Business business,
                                               @Param("workCenter") WorkCenter workCenter, Pageable pageable);

    /** The records one person completed (a Technician's whole view of finished work). */
    @EntityGraph(attributePaths = {"equipment", "workCenter", "completedBy"})
    @Query("select r from MaintenanceRecord r where r.business = :business and r.completedBy = :user")
    Page<MaintenanceRecord> recentCompletedBy(@Param("business") Business business,
                                              @Param("user") AppUser user, Pageable pageable);
}
