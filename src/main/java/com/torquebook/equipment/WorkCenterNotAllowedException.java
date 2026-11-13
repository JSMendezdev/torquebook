package com.torquebook.equipment;

/**
 * The work center id sent with a form is unknown, in another business, or outside the
 * caller's scope. One message for all three, so nothing is revealed about which it was.
 */
public class WorkCenterNotAllowedException extends RuntimeException {
    public WorkCenterNotAllowedException() {
        super("Choose a work center from the list.");
    }
}
