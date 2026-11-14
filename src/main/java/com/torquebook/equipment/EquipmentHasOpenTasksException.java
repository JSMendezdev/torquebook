package com.torquebook.equipment;

/** Equipment cannot be moved to another work center while it has open maintenance tasks. */
public class EquipmentHasOpenTasksException extends RuntimeException {
    public EquipmentHasOpenTasksException(long openTasks) {
        super("This equipment has " + openTasks + " open maintenance task" + (openTasks == 1 ? "" : "s")
                + ". Complete or cancel " + (openTasks == 1 ? "it" : "them")
                + " before moving the equipment to another work center.");
    }
}
