package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;

import java.time.Instant;
import java.util.Objects;

public record Material(
        Long id,
        Long courseId,
        String title,
        String content,
        String authorUsername,
        String fileOriginalName,
        String fileKey,
        Instant createdAt
) {
    public Material {
        Objects.requireNonNull(courseId, "Mata kuliah wajib diisi.");
        if (title == null || title.trim().isEmpty()) {
            throw new DomainValidationException("Judul materi wajib diisi.");
        }
        title = title.trim();
        if (title.length() > 160) {
            throw new DomainValidationException("Judul materi maksimal 160 karakter.");
        }
        content = content == null ? "" : content.trim();
        Objects.requireNonNull(authorUsername, "Penulis materi wajib diisi.");
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public boolean hasFile() {
        return fileKey != null && !fileKey.isBlank();
    }
}
