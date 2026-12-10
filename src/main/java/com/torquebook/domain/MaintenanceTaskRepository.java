package com.torquebook.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Bounded lists only (Pageable). Scope follows the task's equipment: one query per scope
 * level (business, department, work center). Status, the due-date cut-off and the search
 * are all in the WHERE clause. Search matches the equipment's code or name, or the card's
 * code or title.
 */
public interface MaintenanceTaskRepository extends JpaRepository<MaintenanceTask, Long> {

    boolean existsByEquipmentAndTaskCardAndStatus(Equipment equipment, TaskCard taskCard, TaskStatus status);

    long countByEquipmentAndStatus(Equipment equipment, TaskStatus status);

    /** The task that was created automatically when this one was completed, if any (Step 11). */
    Optional<MaintenanceTask> findByGeneratedFromAndBusiness(MaintenanceTask generatedFrom, Business business);

    // The detail page shows who scheduled the task, so createdBy is fetched here too. With an
    // @EntityGraph, anything NOT listed is left unloaded, and the page is drawn after the
    // database session has closed (open-in-view is off), so it could not be loaded later.
    @EntityGraph(attributePaths = {"equipment", "equipment.workCenter", "equipment.workCenter.department",
            "taskCard", "createdBy", "assignedTo", "assignedBy"})
    Optional<MaintenanceTask> findByIdAndBusiness(Long id, Business business);

    String MATCHES = " and t.status in :statuses and t.dueDate < :dueBefore"
            + " and (t.equipment.codeKey like :pattern escape '!' or t.equipment.nameKey like :pattern escape '!'"
            + " or t.taskCard.codeKey like :pattern escape '!' or lower(t.taskCard.title) like :pattern escape '!')";

    @EntityGraph(attributePaths = {"equipment", "equipment.workCenter", "equipment.workCenter.department", "taskCard", "assignedTo"})
    @Query("select t from MaintenanceTask t where t.business = :business" + MATCHES)
    Page<MaintenanceTask> searchInBusiness(@Param("business") Business business,
                                           @Param("statuses") Collection<TaskStatus> statuses,
                                           @Param("dueBefore") LocalDate dueBefore,
                                           @Param("pattern") String pattern, Pageable pageable);

    @EntityGraph(attributePaths = {"equipment", "equipment.workCenter", "equipment.workCenter.department", "taskCard", "assignedTo"})
    @Query("select t from MaintenanceTask t where t.business = :business"
            + " and t.equipment.workCenter.department = :department" + MATCHES)
    Page<MaintenanceTask> searchInDepartment(@Param("business") Business business,
                                             @Param("department") Department department,
                                             @Param("statuses") Collection<TaskStatus> statuses,
                                             @Param("dueBefore") LocalDate dueBefore,
                                             @Param("pattern") String pattern, Pageable pageable);

    @EntityGraph(attributePaths = {"equipment", "equipment.workCenter", "equipment.workCenter.department", "taskCard", "assignedTo"})
    @Query("select t from MaintenanceTask t where t.business = :business"
            + " and t.equipment.workCenter = :workCenter" + MATCHES)
    Page<MaintenanceTask> searchInWorkCenter(@Param("business") Business business,
                                             @Param("workCenter") WorkCenter workCenter,
                                             @Param("statuses") Collection<TaskStatus> statuses,
                                             @Param("dueBefore") LocalDate dueBefore,
                                             @Param("pattern") String pattern, Pageable pageable);

    /** The tasks assigned to one person (a Technician's whole view, and everyone's "My tasks"). */
    @EntityGraph(attributePaths = {"equipment", "equipment.workCenter", "equipment.workCenter.department", "taskCard", "assignedTo"})
    @Query("select t from MaintenanceTask t where t.business = :business and t.assignedTo = :user" + MATCHES)
    Page<MaintenanceTask> searchAssignedTo(@Param("business") Business business,
                                           @Param("user") AppUser user,
                                           @Param("statuses") Collection<TaskStatus> statuses,
                                           @Param("dueBefore") LocalDate dueBefore,
                                           @Param("pattern") String pattern, Pageable pageable);

    // ---- dashboard (Step 7): OPEN tasks whose due date is in a range, one query per scope level ----
    // "Overdue" is the range that ends before today; "upcoming" is the range that starts today.

    String OPEN_DUE = " and t.status = com.torquebook.domain.TaskStatus.OPEN"
            + " and t.dueDate >= :from and t.dueDate < :before";

    @EntityGraph(attributePaths = {"equipment", "equipment.workCenter", "equipment.workCenter.department", "taskCard", "assignedTo"})
    @Query("select t from MaintenanceTask t where t.business = :business" + OPEN_DUE)
    Page<MaintenanceTask> openDueInBusiness(@Param("business") Business business,
                                            @Param("from") LocalDate from, @Param("before") LocalDate before,
                                            Pageable pageable);

    @EntityGraph(attributePaths = {"equipment", "equipment.workCenter", "equipment.workCenter.department", "taskCard", "assignedTo"})
    @Query("select t from MaintenanceTask t where t.business = :business"
            + " and t.equipment.workCenter.department = :department" + OPEN_DUE)
    Page<MaintenanceTask> openDueInDepartment(@Param("business") Business business,
                                              @Param("department") Department department,
                                              @Param("from") LocalDate from, @Param("before") LocalDate before,
                                              Pageable pageable);

    @EntityGraph(attributePaths = {"equipment", "equipment.workCenter", "equipment.workCenter.department", "taskCard", "assignedTo"})
    @Query("select t from MaintenanceTask t where t.business = :business"
            + " and t.equipment.workCenter = :workCenter" + OPEN_DUE)
    Page<MaintenanceTask> openDueInWorkCenter(@Param("business") Business business,
                                              @Param("workCenter") WorkCenter workCenter,
                                              @Param("from") LocalDate from, @Param("before") LocalDate before,
                                              Pageable pageable);

    @EntityGraph(attributePaths = {"equipment", "equipment.workCenter", "equipment.workCenter.department", "taskCard", "assignedTo"})
    @Query("select t from MaintenanceTask t where t.business = :business and t.assignedTo = :user" + OPEN_DUE)
    Page<MaintenanceTask> openDueAssignedTo(@Param("business") Business business,
                                            @Param("user") AppUser user,
                                            @Param("from") LocalDate from, @Param("before") LocalDate before,
                                            Pageable pageable);

    /** Does this person have an OPEN task on this machine? (Decides a Technician's equipment access.) */
    boolean existsByEquipmentAndAssignedToAndStatus(Equipment equipment, AppUser assignedTo, TaskStatus status);

    /**
     * Cancels every OPEN task of one machine in a single UPDATE statement and frees their
     * slots. Returns how many were cancelled. It runs inside the caller's transaction.
     * flush/clear: pending changes are written first, and cached objects are dropped
     * afterwards so nothing in memory still says "OPEN".
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update MaintenanceTask t set t.status = com.torquebook.domain.TaskStatus.CANCELLED,"
            + " t.openSlot = null, t.cancelReason = :reason, t.version = t.version + 1"
            + " where t.equipment = :equipment and t.status = com.torquebook.domain.TaskStatus.OPEN")
    int cancelOpenFor(@Param("equipment") Equipment equipment, @Param("reason") String reason);

    /**
     * Takes every OPEN task away from one person in a single UPDATE (used when their account
     * is disabled, or their role or work center changes). Returns how many were unassigned.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update MaintenanceTask t set t.assignedTo = null, t.assignedBy = null, t.assignedAt = null,"
            + " t.version = t.version + 1"
            + " where t.assignedTo = :user and t.status = com.torquebook.domain.TaskStatus.OPEN")
    int unassignOpenFor(@Param("user") AppUser user);
}
