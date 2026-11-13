package com.torquebook.equipment;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * The machine does not exist OR the user may not see it. Both give the same 404, so the
 * response never reveals that a machine exists in another department or business.
 */
@ResponseStatus(HttpStatus.NOT_FOUND)
public class EquipmentNotFoundException extends RuntimeException {
    public EquipmentNotFoundException() {
        super("Equipment not found.");
    }
}
