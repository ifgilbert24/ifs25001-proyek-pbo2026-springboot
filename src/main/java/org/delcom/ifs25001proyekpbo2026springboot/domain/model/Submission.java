package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

import java.time.Instant;
import java.util.Objects;

public record Submission(
        Long id,
        Long assignmentId,
        Long studentUserId,
        String fileOriginalName,
        String fileKey,
        Instant submittedAt,
        int attempt,
        SubmissionStatus status,
        Double aiScore,
        String aiConfidence,
        String aiBreakdown,
        String aiFeedback,
        Instant aiGradedAt,
        String failureNote,
        Double finalScore,
        String finalFeedback,
        Instant approvedAt,
        String approvedBy
) {
    public Submission {
        Objects.requireNonNull(assignmentId, "Tugas wajib diisi.");
        Objects.requireNonNull(studentUserId, "Mahasiswa wajib diisi.");
        Objects.requireNonNull(fileOriginalName, "Nama berkas wajib diisi.");
        Objects.requireNonNull(fileKey, "Lokasi berkas wajib diisi.");
        if (submittedAt == null) {
            submittedAt = Instant.now();
        }
        if (status == null) {
            status = SubmissionStatus.BELUM;
        }
    }

    public boolean isFinal() {
        return status == SubmissionStatus.FINAL;
    }
}
