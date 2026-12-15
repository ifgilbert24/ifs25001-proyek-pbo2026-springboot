package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;

import java.util.Locale;
import java.util.Objects;

public record Course(
        Long id,
        String code,
        String name,
        int credits,
        int semester,
        Long lecturerUserId
) {
    public Course {
        code = normalizeCode(code);
        name = normalizeName(name);
        if (credits < 1 || credits > 6) {
            throw new DomainValidationException("SKS mata kuliah harus di antara 1 sampai 6.");
        }
        if (semester < 1 || semester > 14) {
            throw new DomainValidationException("Semester harus di antara 1 sampai 14.");
        }
        Objects.requireNonNull(lecturerUserId, "Dosen pengampu wajib dipilih.");
    }

    public static String normalizeCode(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new DomainValidationException("Kode mata kuliah wajib diisi.");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() > 20 || !normalized.matches("^[A-Z0-9_-]{2,20}$")) {
            throw new DomainValidationException("Kode mata kuliah harus 2 sampai 20 karakter huruf/angka.");
        }
        return normalized;
    }

    public static String normalizeName(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new DomainValidationException("Nama mata kuliah wajib diisi.");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 120) {
            throw new DomainValidationException("Nama mata kuliah maksimal 120 karakter.");
        }
        return trimmed;
    }
}
