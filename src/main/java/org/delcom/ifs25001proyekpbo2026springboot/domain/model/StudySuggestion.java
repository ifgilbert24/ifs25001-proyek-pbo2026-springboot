package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

import java.time.Instant;
import java.util.Objects;

public record StudySuggestion(
        Long id,
        Long studentUserId,
        Long courseId,
        String title,
        SuggestionKind kind,
        String topic,
        String keywords,
        String reason,
        String exercise,
        String answerKey,
        Instant createdAt
) {
    public StudySuggestion {
        Objects.requireNonNull(studentUserId, "Mahasiswa wajib diisi.");
        Objects.requireNonNull(courseId, "Mata kuliah wajib diisi.");
        Objects.requireNonNull(title, "Judul saran wajib diisi.");
        Objects.requireNonNull(kind, "Jenis saran wajib diisi.");
        topic = topic == null ? "" : topic;
        keywords = (keywords == null || keywords.isBlank()) ? title : keywords;
        reason = reason == null ? "" : reason;
        exercise = exercise == null ? "" : exercise;
        answerKey = answerKey == null ? "" : answerKey;
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public static StudySuggestion fromProposal(Long studentUserId, Long courseId, SuggestionProposal p) {
        return new StudySuggestion(
                null,
                studentUserId,
                courseId,
                p.title(),
                p.kind(),
                p.topic(),
                p.keywords(),
                p.reason(),
                p.exercise(),
                p.answerKey(),
                Instant.now()
        );
    }
}
