package com.torquebook.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring writes the implementation of this interface for us. Lists are bounded (Pageable) and
 * scoped in the WHERE clause; see DepartmentRepository. People are searched by display name
 * or username, ignoring letter case.
 */
public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByUsername(String username);

    boolean existsByUsername(String username);

    /** One person, only if they belong to this business (tenant isolation in the query). */
    Optional<AppUser> findByIdAndBusiness(Long id, Business business);

    /**
     * People who can be given a task in one work center: enabled users of that work center
     * whose role is in the given list. Id and "Name (Role)" only, capped by the Pageable.
     */
    @Query("select new com.torquebook.domain.Option(u.id, u.displayName) from AppUser u"
            + " where u.business = :business and u.workCenter = :workCenter and u.enabled = true"
            + " and u.role in :roles order by u.displayName, u.id")
    List<Option> assigneeOptions(@Param("business") Business business,
                                 @Param("workCenter") WorkCenter workCenter,
                                 @Param("roles") Collection<Role> roles, Pageable limit);

    String MATCHES = " and (lower(u.displayName) like :pattern escape '!'"
            + " or lower(u.username) like :pattern escape '!')";

    @EntityGraph(attributePaths = {"department", "workCenter"})
    @Query("select u from AppUser u where u.business = :business" + MATCHES)
    Page<AppUser> searchInBusiness(@Param("business") Business business,
                                   @Param("pattern") String pattern, Pageable pageable);

    @EntityGraph(attributePaths = {"department", "workCenter"})
    @Query("select u from AppUser u where u.business = :business and u.department = :department" + MATCHES)
    Page<AppUser> searchInDepartment(@Param("business") Business business,
                                     @Param("department") Department department,
                                     @Param("pattern") String pattern, Pageable pageable);

    @EntityGraph(attributePaths = {"department", "workCenter"})
    @Query("select u from AppUser u where u.business = :business and u.workCenter = :workCenter" + MATCHES)
    Page<AppUser> searchInWorkCenter(@Param("business") Business business,
                                     @Param("workCenter") WorkCenter workCenter,
                                     @Param("pattern") String pattern, Pageable pageable);
}
