package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;

import java.util.Locale;
import java.util.Optional;

/**
 * Program studi beserta awalan wajib username dan NIM mahasiswanya:
 * Informatika (ifs / 11S), Sistem Informasi (iss / 12S), Teknik Elektro (els / 13S).
 */
public enum StudyProgram {
    INFORMATIKA("Informatika", "ifs", "11S"),
    SISTEM_INFORMASI("Sistem Informasi", "iss", "12S"),
    TEKNIK_ELEKTRO("Teknik Elektro", "els", "13S");

    private final String label;
    private final String usernamePrefix;
    private final String nimPrefix;

    StudyProgram(String label, String usernamePrefix, String nimPrefix) {
        this.label = label;
        this.usernamePrefix = usernamePrefix;
        this.nimPrefix = nimPrefix;
    }

    public String label() {
        return label;
    }

    public String usernamePrefix() {
        return usernamePrefix;
    }

    public String nimPrefix() {
        return nimPrefix;
    }

    public static Optional<StudyProgram> fromText(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String trimmed = raw.trim().toLowerCase(Locale.ROOT);
        if ("teknik informatika".equals(trimmed)) {
            return Optional.of(INFORMATIKA);
        }
        for (StudyProgram p : values()) {
            if (p.name().equalsIgnoreCase(trimmed) || p.label.toLowerCase(Locale.ROOT).equals(trimmed)) {
                return Optional.of(p);
            }
        }
        return Optional.empty();
    }

    public void validateUsername(String username) {
        if (!startsWithAndHasSuffix(username, usernamePrefix)) {
            throw new DomainValidationException(
                    "Username prodi " + label + " harus diawali \"" + usernamePrefix
                            + "\" (contoh: " + usernamePrefix + "25001)."
            );
        }
    }

    public void validateNim(String nim) {
        if (!startsWithAndHasSuffix(nim, nimPrefix)) {
            throw new DomainValidationException(
                    "NIM prodi " + label + " harus diawali \"" + nimPrefix
                            + "\" (contoh: " + nimPrefix + "25001)."
            );
        }
    }

    private static boolean startsWithAndHasSuffix(String text, String prefix) {
        return text != null
                && text.length() > prefix.length()
                && text.regionMatches(true, 0, prefix, 0, prefix.length());
    }
}
