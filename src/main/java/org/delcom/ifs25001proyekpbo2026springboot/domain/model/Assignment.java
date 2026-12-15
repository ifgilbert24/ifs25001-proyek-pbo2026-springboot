package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

public record Assignment(
        Long id,
        Long courseId,
        String title,
        String description,
        LocalDate dueDate,
        String rubric,
        String fileOriginalName,
        String fileKey,
        Instant createdAt
) {
    public Assignment {
        Objects.requireNonNull(courseId, "Mata kuliah wajib diisi.");
        if (title == null || title.trim().isEmpty()) {
            throw new DomainValidationException("Judul tugas wajib diisi.");
        }
        title = title.trim();
        if (title.length() > 160) {
            throw new DomainValidationException("Judul tugas maksimal 160 karakter.");
        }
        description = description == null ? "" : description.trim();
        Objects.requireNonNull(dueDate, "Tenggat tugas wajib diisi.");
        rubric = rubric == null ? "" : rubric.trim();
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public boolean hasFile() {
        return fileKey != null && !fileKey.isBlank();
    }
}
