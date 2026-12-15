package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;

import java.time.Instant;
import java.util.Objects;

public record Enrollment(
        Long id,
        Long studentUserId,
        Long courseId,
        Double assignmentScore,
        Double midtermScore,
        Double finalExamScore,
        boolean graded,
        Instant enrolledAt,
        Instant gradedAt,
        String gradedBy
) {
    public Enrollment {
        Objects.requireNonNull(studentUserId, "Mahasiswa wajib diisi.");
        Objects.requireNonNull(courseId, "Mata kuliah wajib diisi.");
        if (graded) {
            validateScore(assignmentScore, "Tugas");
            validateScore(midtermScore, "UTS");
            validateScore(finalExamScore, "UAS");
        }
        if (enrolledAt == null) {
            enrolledAt = Instant.now();
        }
    }

    public static Enrollment taken(Long studentUserId, Long courseId) {
        return new Enrollment(null, studentUserId, courseId, null, null, null, false, Instant.now(), null, null);
    }

    public Enrollment withScores(double assignment, double midterm, double finalExam, String actorUsername) {
        validateScore(assignment, "Tugas");
        validateScore(midterm, "UTS");
        validateScore(finalExam, "UAS");
        return new Enrollment(id, studentUserId, courseId, assignment, midterm, finalExam,
                true, enrolledAt, Instant.now(), actorUsername);
    }

    public Enrollment cleared() {
        return new Enrollment(id, studentUserId, courseId, null, null, null, false, enrolledAt, null, null);
    }

    public double finalScore() {
        if (!graded || assignmentScore == null || midtermScore == null || finalExamScore == null) {
            return 0.0;
        }
        return 0.3 * assignmentScore + 0.3 * midtermScore + 0.4 * finalExamScore;
    }

    public Grade grade() {
        return Grade.fromScore(finalScore());
    }

    private static void validateScore(Double value, String label) {
        if (value == null || Double.isNaN(value) || value < 0 || value > 100) {
            throw new DomainValidationException("Nilai " + label + " harus di antara 0 sampai 100.");
        }
    }
}
