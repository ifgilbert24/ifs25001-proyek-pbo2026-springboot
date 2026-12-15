package org.delcom.ifs25001proyekpbo2026springboot.domain;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Assignment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Enrollment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Grade;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Schedule;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StudyProgram;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Submission;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SubmissionStatus;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SuggestionKind;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.AiGuardrail;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.AssignmentAverageCalculator;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.GradeCalculator;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.PasswordGenerator;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.ScheduleConflictChecker;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.SearchLinkBuilder;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DomainModelsAndServicesTest {

    @Test
    void userNormalizationAndPasswordRules() {
        assertThat(User.normalizeUsername("  IFS25001  ")).isEqualTo("ifs25001");
        assertThat(User.normalizeEmail("  Student@Del.ac.id ")).isEqualTo("student@del.ac.id");
        assertThat(User.normalizeEmail("   ")).isNull();
        assertThatThrownBy(() -> User.normalizeUsername("ab"))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> User.normalizeEmail("not-an-email"))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> User.validateRawPassword("short123"))
                .isInstanceOf(DomainValidationException.class);
        User.validateRawPassword("panjang-aman-10");
        assertThat(Role.ADMIN.label()).isEqualTo("Administrator");
    }

    @Test
    void studyProgramValidatesUsernameAndNim() {
        assertThat(StudyProgram.fromText("Teknik Informatika")).contains(StudyProgram.INFORMATIKA);
        assertThat(StudyProgram.fromText("SISTEM INFORMASI")).contains(StudyProgram.SISTEM_INFORMASI);
        assertThat(StudyProgram.fromText("TEKNIK_ELEKTRO")).contains(StudyProgram.TEKNIK_ELEKTRO);

        StudyProgram.INFORMATIKA.validateUsername("ifs25001");
        StudyProgram.INFORMATIKA.validateNim("11S25001");

        assertThatThrownBy(() -> StudyProgram.INFORMATIKA.validateUsername("xyz25001"))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> StudyProgram.INFORMATIKA.validateUsername("ifs"))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> StudyProgram.SISTEM_INFORMASI.validateNim("11S25001"))
                .isInstanceOf(DomainValidationException.class);
    }

    @Test
    void gradeAndGpaCalculationsMatchNicosRules() {
        assertThat(GradeCalculator.finalScore(80, 70, 90)).isEqualTo(81.0);
        assertThat(Grade.fromScore(85.0)).isEqualTo(Grade.A);
        assertThat(Grade.fromScore(81.0)).isEqualTo(Grade.A_MIN);
        assertThat(Grade.fromScore(39.9)).isEqualTo(Grade.E);

        Course c1 = new Course(1L, "IF101", "Dasar Pemrograman", 3, 1, 10L);
        Course c2 = new Course(2L, "IF102", "Matematika Diskrit", 3, 1, 10L);
        Course c3 = new Course(3L, "IF201", "Struktur Data", 4, 2, 10L);
        Course c4 = new Course(4L, "IF202", "Basis Data", 2, 2, 10L);

        Enrollment e1 = Enrollment.taken(100L, 1L).withScores(90, 90, 90, "dosen"); // A = 4.0
        Enrollment e2 = Enrollment.taken(100L, 2L).withScores(45, 45, 45, "dosen"); // D = 1.0 (still passed)
        Enrollment e3 = Enrollment.taken(100L, 3L).withScores(10, 10, 10, "dosen"); // E = 0.0 (not passed)
        Enrollment e4 = Enrollment.taken(100L, 4L); // active, not graded

        Map<Long, Course> courses = Map.of(1L, c1, 2L, c2, 3L, c3, 4L, c4);
        List<Enrollment> list = List.of(e1, e2, e3, e4);

        // (4.0*3 + 1.0*3 + 0.0*4) / 10 = 15 / 10 = 1.5
        assertThat(GradeCalculator.gpa(list, courses)).isEqualTo(1.5);
        assertThat(GradeCalculator.passedCredits(list, courses)).isEqualTo(6);
        assertThat(GradeCalculator.activeCredits(list, courses)).isEqualTo(2);
        assertThat(GradeCalculator.gpaPerSemester(list, courses))
                .containsEntry(1, 2.5)
                .containsEntry(2, 0.0);

        assertThat(GradeCalculator.predicate(3.75)).isEqualTo("Dengan Pujian");
        assertThat(GradeCalculator.predicate(3.25)).isEqualTo("Sangat Memuaskan");
        assertThat(GradeCalculator.predicate(2.75)).isEqualTo("Memuaskan");
        assertThat(GradeCalculator.predicate(1.5)).isEqualTo("Cukup");
        assertThat(GradeCalculator.predicate(0.0)).isEqualTo("-");
    }

    @Test
    void scheduleConflictDetectionRejectsRoomOrLecturerOverlapAndAllowsTouchingBounds() {
        Course c1 = new Course(1L, "IF101", "Alpro", 3, 1, 10L);
        Course c2 = new Course(2L, "IF102", "Struktur Data", 3, 1, 20L);
        Course c3SameLecturer = new Course(3L, "IF103", "PBO", 3, 1, 10L);

        Schedule existing = new Schedule(1L, 1L, 1, LocalTime.of(8, 0), LocalTime.of(10, 0), "R.101");
        Map<Long, Course> courses = Map.of(1L, c1, 2L, c2, 3L, c3SameLecturer);

        // Same room + overlapping time -> rejected
        Schedule roomConflict = new Schedule(null, 2L, 1, LocalTime.of(9, 0), LocalTime.of(11, 0), "R.101");
        assertThatThrownBy(() -> ScheduleConflictChecker.ensureNoConflict(roomConflict, c2, List.of(existing), courses))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("R.101");

        // Different room + same lecturer + overlapping time -> rejected
        Schedule lecturerConflict = new Schedule(null, 3L, 1, LocalTime.of(9, 0), LocalTime.of(11, 0), "R.102");
        assertThatThrownBy(() -> ScheduleConflictChecker.ensureNoConflict(lecturerConflict, c3SameLecturer, List.of(existing), courses))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("Dosen pengampu");

        // Touching bounds (10:00-12:00) in same room -> allowed
        Schedule touching = new Schedule(null, 2L, 1, LocalTime.of(10, 0), LocalTime.of(12, 0), "R.101");
        ScheduleConflictChecker.ensureNoConflict(touching, c2, List.of(existing), courses);

        // Updating self excluded from conflict check
        Schedule updatingSelf = new Schedule(1L, 1L, 1, LocalTime.of(8, 0), LocalTime.of(10, 30), "R.101");
        ScheduleConflictChecker.ensureNoConflict(updatingSelf, c1, List.of(existing), courses);
    }

    @Test
    void assignmentAverageCalculatorFollowsFinalAndOverdueRules() {
        LocalDate today = LocalDate.of(2026, 12, 15);
        Assignment finalPast = new Assignment(1L, 1L, "T1", "", today.minusDays(5), null, null, null, Instant.now());
        Assignment missingOverdue = new Assignment(2L, 1L, "T2", "", today.minusDays(1), null, null, null, Instant.now());
        Assignment futureMissing = new Assignment(3L, 1L, "T3", "", today.plusDays(3), null, null, null, Instant.now());
        Assignment submittedDraft = new Assignment(4L, 1L, "T4", "", today.minusDays(2), null, null, null, Instant.now());

        Submission s1 = new Submission(10L, 1L, 5L, "t1.txt", "k1", Instant.now(), 1, SubmissionStatus.FINAL,
                80.0, "tinggi", "", "", Instant.now(), null, 80.0, "Bagus", Instant.now(), "dosen");
        Submission s4 = new Submission(11L, 4L, 5L, "t4.txt", "k4", Instant.now(), 1, SubmissionStatus.DRAFT_AI,
                90.0, "tinggi", "", "", Instant.now(), null, null, null, null, null);

        OptionalDouble avg = AssignmentAverageCalculator.calculate(
                List.of(finalPast, missingOverdue, futureMissing, submittedDraft),
                List.of(s1, s4),
                today
        );
        // Only finalPast (80) and missingOverdue (0) count -> 40.0
        assertThat(avg).hasValue(40.0);
        assertThat(AssignmentAverageCalculator.calculate(List.of(futureMissing), List.of(), today)).isEmpty();
    }

    @Test
    void guardrailSearchLinkAndPasswordGeneratorWork() {
        assertThat(AiGuardrail.sanitize("Hubungi nicolas@del.ac.id atau +62 812-3456-7890"))
                .isEqualTo("Hubungi [email] atau [nomor]");
        assertThat(AiGuardrail.isAcademicIntegrityViolation("Tolong kerjakan tugas saya sekarang")).isTrue();
        assertThat(AiGuardrail.isAcademicIntegrityViolation("Berapa IPK saya semester ini?")).isFalse();
        assertThat(AiGuardrail.stripMarkdownFormatting("## Ringkasan\n**IPK** Anda `3.75`")).isEqualTo("Ringkasan\nIPK Anda 3.75");
        assertThat(AiGuardrail.hasUngroundedNumbers("IPK Anda 3.99 dari 24 SKS", "IPK 3.75 SKS 24")).isTrue();
        assertThat(AiGuardrail.hasUngroundedNumbers("IPK Anda 3.75 dari 24 SKS", "IPK 3.75 SKS 24")).isFalse();

        assertThat(SearchLinkBuilder.buildUrl(SuggestionKind.VIDEO, "binary search tree", "BST"))
                .startsWith("https://www.youtube.com/results?search_query=binary+search+tree");
        assertThat(SearchLinkBuilder.buildUrl(SuggestionKind.LATIHAN, "rekrusi", "Rekursi"))
                .startsWith("https://www.google.com/search?q=")
                .contains("latihan+soal");

        String generated = PasswordGenerator.generateTemporary();
        assertThat(generated).hasSize(12);
        User.validateRawPassword(generated);
    }
}
