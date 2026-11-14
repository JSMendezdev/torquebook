package com.torquebook.equipment;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Equipment;

/**
 * What the equipment rules need to know about maintenance tasks, and nothing more. The
 * equipment package owns this interface and the tasks package implements it, so equipment
 * code does not depend on task code (dependency inversion).
 */
public interface OpenTaskGuard {

    /** How many OPEN tasks this machine has. */
    long countOpenFor(Equipment equipment);

    /** Does this person have an OPEN task assigned to them on this machine? */
    boolean hasOpenTaskAssignedTo(Equipment equipment, AppUser user);

    /** Cancels all of this machine's OPEN tasks inside the caller's transaction; returns the count. */
    int cancelAllFor(Equipment equipment, String reason);
}
