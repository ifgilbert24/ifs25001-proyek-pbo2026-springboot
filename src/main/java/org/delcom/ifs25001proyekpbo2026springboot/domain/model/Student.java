package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;

import java.time.Year;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

public record Student(
        Long userId,
        String nim,
        StudyProgram studyProgram,
        int entryYear,
        Long advisorUserId
) {
    private static final Pattern NIM_PATTERN = Pattern.compile("^[A-Z0-9]{3,20}$");

    public Student {
        Objects.requireNonNull(studyProgram, "Program studi wajib dipilih.");
        nim = normalizeNim(nim);
        studyProgram.validateNim(nim);
        int currentYear = Year.now().getValue();
        if (entryYear < 1990 || entryYear > currentYear + 1) {
            throw new DomainValidationException("Angkatan harus di antara 1990 sampai " + (currentYear + 1) + ".");
        }
    }

    public static String normalizeNim(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new DomainValidationException("NIM wajib diisi.");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (!NIM_PATTERN.matcher(normalized).matches()) {
            throw new DomainValidationException("NIM harus 3 sampai 20 karakter huruf/angka tanpa spasi.");
        }
        return normalized;
    }

    public Student withAdvisor(Long nextAdvisorId) {
        return new Student(userId, nim, studyProgram, entryYear, nextAdvisorId);
    }
}
