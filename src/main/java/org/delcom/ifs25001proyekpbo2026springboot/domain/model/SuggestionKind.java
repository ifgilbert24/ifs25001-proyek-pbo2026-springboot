package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

import java.util.Locale;
import java.util.Optional;

public enum SuggestionKind {
    MATERI("Materi"),
    VIDEO("Video"),
    LATIHAN("Latihan");

    private final String label;

    SuggestionKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static Optional<SuggestionKind> fromText(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (SuggestionKind kind : values()) {
            if (kind.name().equals(normalized) || kind.label.toUpperCase(Locale.ROOT).equals(normalized)) {
                return Optional.of(kind);
            }
        }
        return Optional.empty();
    }
}
