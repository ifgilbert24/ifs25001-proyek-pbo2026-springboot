package org.delcom.ifs25001proyekpbo2026springboot.domain.exception;

public class DuplicateUsernameException extends RuntimeException {
    public DuplicateUsernameException(String username) {
        super("Nama pengguna '" + username + "' sudah digunakan. Pilih nama pengguna lain.");
    }
}
