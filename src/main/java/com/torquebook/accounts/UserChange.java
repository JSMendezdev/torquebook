package com.torquebook.accounts;

import com.torquebook.domain.AppUser;

/** The saved account, and how many open tasks were taken away from the person by the change. */
public record UserChange(AppUser user, int unassignedTasks) {
}
