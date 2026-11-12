package com.torquebook.equipment;

import com.torquebook.domain.Business;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.EquipmentRepository;
import com.torquebook.domain.WorkCenter;
import com.torquebook.org.DuplicateNameException;
import com.torquebook.org.NameRules;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registers equipment, applying the text rules before touching the database.
 * Who may register, and where (role and department scope), is checked by the caller; that
 * arrives with the web pages in Part C. In Part A only the demo seeder and tests call this.
 */
@Service
public class EquipmentService {

    private final EquipmentRepository equipment;

    public EquipmentService(EquipmentRepository equipment) {
        this.equipment = equipment;
    }

    @Transactional
    public Equipment register(Business business, WorkCenter workCenter, EquipmentInput input) {
        if (workCenter == null || !workCenter.getBusiness().getId().equals(business.getId())) {
            throw new IllegalArgumentException("Work center does not belong to this business.");
        }
        String name = NameRules.normalize(input.name(), "Equipment name");
        String code = NameRules.normalize(input.equipmentCode(), "Equipment code");
        String manufacturer = NameRules.normalizeOptional(input.manufacturer(), "Manufacturer");
        String model = NameRules.normalizeOptional(input.model(), "Model");
        String serial = NameRules.normalizeOptional(input.serialNumber(), "Serial number");

        if (equipment.existsByBusinessAndNameKey(business, NameRules.key(name))) {
            throw duplicateName(name);
        }
        if (equipment.existsByBusinessAndCodeKey(business, NameRules.key(code))) {
            throw duplicateCode(code);
        }
        try {
            return equipment.saveAndFlush(
                    new Equipment(business, workCenter, name, code, manufacturer, model, serial));
        } catch (DataIntegrityViolationException e) {
            // Two requests racing past the checks above: the database is the final guard.
            throw translate(e, name, code);
        }
    }

    /**
     * Works out WHICH database rule was broken from the constraint name in the error, instead
     * of assuming every integrity error is a duplicate. Anything unrecognised is rethrown
     * unchanged so a real bug is not hidden behind a "duplicate" message.
     */
    static RuntimeException translate(DataIntegrityViolationException e, String name, String code) {
        String detail = String.valueOf(e.getMostSpecificCause().getMessage()).toLowerCase(Locale.ROOT);
        if (detail.contains(Equipment.UK_NAME)) return duplicateName(name);
        if (detail.contains(Equipment.UK_CODE)) return duplicateCode(code);
        return e;
    }

    private static DuplicateNameException duplicateName(String name) {
        return new DuplicateNameException("Equipment named \"" + name + "\" already exists.");
    }

    private static DuplicateNameException duplicateCode(String code) {
        return new DuplicateNameException("Equipment code \"" + code + "\" is already in use.");
    }
}
