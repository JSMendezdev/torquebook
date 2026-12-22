package com.torquebook.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Calculator history. Every method takes the person AND their business, so one person's
 * entries can never be read or erased by anyone else. There is no method that works on a
 * single entry by id, and none that lists everybody's.
 */
public interface CalcEntryRepository extends Repository<CalcEntry, Long> {

    CalcEntry save(CalcEntry entry);

    Page<CalcEntry> findByUserAndBusiness(AppUser user, Business business, Pageable pageable);

    long countByUserAndBusiness(AppUser user, Business business);

    /** "Clear history": one DELETE statement for all of this person's entries. Returns how many. */
    @Modifying
    @Query("delete from CalcEntry c where c.user = :user and c.business = :business")
    int deleteAllOf(@Param("user") AppUser user, @Param("business") Business business);
}
