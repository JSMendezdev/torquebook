package com.torquebook.equipment;

/** Retired equipment is final: its details can no longer be changed. */
public class EquipmentLockedException extends RuntimeException {
    public EquipmentLockedException() {
        super("Retired equipment cannot be changed.");
    }
}
