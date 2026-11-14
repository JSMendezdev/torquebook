package com.torquebook.tasks;

import com.torquebook.domain.TaskStatus;
import java.util.EnumSet;
import java.util.Set;

/** Which tasks a list shows. OVERDUE is OPEN tasks whose due date is before today. */
public enum TaskFilter {
    OPEN("Open", EnumSet.of(TaskStatus.OPEN), false),
    OVERDUE("Overdue", EnumSet.of(TaskStatus.OPEN), true),
    COMPLETED("Completed", EnumSet.of(TaskStatus.COMPLETED), false),
    CANCELLED("Cancelled", EnumSet.of(TaskStatus.CANCELLED), false),
    ALL("All", EnumSet.allOf(TaskStatus.class), false);

    private final String label;
    private final Set<TaskStatus> statuses;
    private final boolean onlyBeforeToday;

    TaskFilter(String label, Set<TaskStatus> statuses, boolean onlyBeforeToday) {
        this.label = label;
        this.statuses = statuses;
        this.onlyBeforeToday = onlyBeforeToday;
    }

    public String getLabel() { return label; }
    public Set<TaskStatus> statuses() { return statuses; }
    public boolean onlyBeforeToday() { return onlyBeforeToday; }

    /** Reads the value from the address bar; anything unknown means OPEN. */
    public static TaskFilter from(String raw) {
        for (TaskFilter f : values()) {
            if (f.name().equalsIgnoreCase(raw)) return f;
        }
        return OPEN;
    }
}
