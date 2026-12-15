package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;

import java.util.Locale;
import java.util.regex.Pattern;

public record Lecturer(
        Long userId,
        String nidn,
        String expertise
) {
    private static final Pattern NIDN_PATTERN = Pattern.compile("^[a-zA-Z0-9]{3,20}$");

    public Lecturer {
        nidn = normalizeNidn(nidn);
        if (expertise == null || expertise.trim().isEmpty()) {
            throw new DomainValidationException("Bidang keahlian dosen wajib diisi.");
        }
        expertise = expertise.trim();
        if (expertise.length() > 120) {
            throw new DomainValidationException("Bidang keahlian maksimal 120 karakter.");
        }
    }

    public static String normalizeNidn(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new DomainValidationException("NIDN wajib diisi.");
        }
        String trimmed = raw.trim().toLowerCase(Locale.ROOT);
        if (!NIDN_PATTERN.matcher(trimmed).matches()) {
            throw new DomainValidationException("NIDN harus 3 sampai 20 karakter huruf/angka.");
        }
        return trimmed;
    }
}
