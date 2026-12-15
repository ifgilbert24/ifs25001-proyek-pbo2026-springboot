package org.delcom.ifs25001proyekpbo2026springboot.domain.exception;

public class ForbiddenActionException extends RuntimeException {
    public ForbiddenActionException(String message) {
        super(message);
    }
}
