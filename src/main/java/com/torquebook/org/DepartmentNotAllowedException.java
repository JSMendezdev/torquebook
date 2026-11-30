package com.torquebook.org;

/** The department id from a form is unknown, in another business, or outside the caller's scope. */
public class DepartmentNotAllowedException extends RuntimeException {
    public DepartmentNotAllowedException() {
        super("Choose a department from your business.");
    }
}
