package com.torquebook.equipment;

/** The raw text a user typed for one machine, before any rule is applied. */
public record EquipmentInput(String name, String equipmentCode, String manufacturer,
                             String model, String serialNumber) {
}
