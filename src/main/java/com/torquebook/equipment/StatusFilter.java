package com.torquebook.equipment;

import com.torquebook.domain.EquipmentStatus;
import java.util.EnumSet;
import java.util.Set;

/** Which statuses an equipment list shows. Retired machines are hidden unless asked for. */
public enum StatusFilter {
    CURRENT("Active and out of service", EnumSet.of(EquipmentStatus.ACTIVE, EquipmentStatus.OUT_OF_SERVICE)),
    RETIRED("Retired", EnumSet.of(EquipmentStatus.RETIRED)),
    ALL("All", EnumSet.allOf(EquipmentStatus.class));

    private final String label;
    private final Set<EquipmentStatus> statuses;

    StatusFilter(String label, Set<EquipmentStatus> statuses) {
        this.label = label;
        this.statuses = statuses;
    }

    public String getLabel() { return label; }
    public Set<EquipmentStatus> statuses() { return statuses; }

    /** Reads the value from the address bar; anything unknown means CURRENT. */
    public static StatusFilter from(String raw) {
        for (StatusFilter f : values()) {
            if (f.name().equalsIgnoreCase(raw)) return f;
        }
        return CURRENT;
    }
}
