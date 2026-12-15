package org.delcom.ifs25001proyekpbo2026springboot.domain.exception;

public class DomainValidationException extends RuntimeException {
    public DomainValidationException(String message) {
        super(message);
    }
}
