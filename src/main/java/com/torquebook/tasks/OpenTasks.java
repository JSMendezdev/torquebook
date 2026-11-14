package com.torquebook.tasks;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.MaintenanceTaskRepository;
import com.torquebook.domain.TaskStatus;
import com.torquebook.equipment.OpenTaskGuard;
import org.springframework.stereotype.Component;

/** The tasks package's answer to the equipment package's questions about open tasks. */
@Component
public class OpenTasks implements OpenTaskGuard {

    private final MaintenanceTaskRepository tasks;

    public OpenTasks(MaintenanceTaskRepository tasks) {
        this.tasks = tasks;
    }

    @Override
    public long countOpenFor(Equipment equipment) {
        return tasks.countByEquipmentAndStatus(equipment, TaskStatus.OPEN);
    }

    @Override
    public boolean hasOpenTaskAssignedTo(Equipment equipment, AppUser user) {
        if (user == null || user.getId() == null) {
            return false; // an account that is not stored cannot have anything assigned to it
        }
        return tasks.existsByEquipmentAndAssignedToAndStatus(equipment, user, TaskStatus.OPEN);
    }

    @Override
    public int cancelAllFor(Equipment equipment, String reason) {
        return tasks.cancelOpenFor(equipment, reason);
    }
}
