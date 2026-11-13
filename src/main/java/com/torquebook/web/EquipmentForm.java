package com.torquebook.web;

import com.torquebook.domain.Equipment;
import com.torquebook.equipment.EquipmentInput;

/** What the equipment form shows and sends back: the raw text, exactly as typed. */
public record EquipmentForm(Long workCenterId, String name, String equipmentCode,
                            String manufacturer, String model, String serialNumber, String status) {

    public static EquipmentForm blank() {
        return new EquipmentForm(null, "", "", "", "", "", "ACTIVE");
    }

    public static EquipmentForm of(Equipment e) {
        return new EquipmentForm(e.getWorkCenter().getId(), e.getName(), e.getEquipmentCode(),
                e.getManufacturer(), e.getModel(), e.getSerialNumber(), e.getStatus().name());
    }

    public EquipmentInput toInput() {
        return new EquipmentInput(name, equipmentCode, manufacturer, model, serialNumber);
    }
}
