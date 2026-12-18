package org.delcom.ifs25001proyekpbo2026springboot.usecase;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ForbiddenActionException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AiGradeResult;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Assignment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Grade;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Submission;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SubmissionStatus;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.UploadedFile;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AiGrader;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.AssignmentAverageCalculator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import org.assertj.core.data.Offset;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GradingAndClassroomUseCaseTest {
    private InMemoryRepos repos;
    private AuthUseCase authUseCase;
    private MasterDataUseCase masterDataUseCase;
    private EnrollmentUseCase enrollmentUseCase;
    private GradingUseCase gradingUseCase;
    private User admin;
    private User lecturer1;
    private User lecturer2;
    private User student1;
    private Course course1;

    @BeforeEach
    void setUp() {
        repos = new InMemoryRepos();
        authUseCase = new AuthUseCase(repos.users, repos.students, repos.lecturers, repos.audit, repos.hasher, repos.tx);
        masterDataUseCase = new MasterDataUseCase(
                new MasterDataUseCase.MasterStores(
                        repos.users, repos.students, repos.lecturers, repos.courses, repos.schedules
                ),
                new MasterDataUseCase.MasterServices(
                        repos.enrollments, repos.audit, repos.hasher, repos.tx
                )
        );
        enrollmentUseCase = new EnrollmentUseCase(
                repos.enrollments, repos.courses, repos.schedules, repos.users, repos.audit, repos.tx
        );
        authUseCase.seedDefaultUsers("admin", "admin", false, "1234");
        admin = repos.users.findByUsername("admin").orElseThrow();
        lecturer1 = masterDataUseCase.createLecturer(
                admin, new MasterDataUseCase.LecturerForm("0401018801", "Jaya Santoso", null, "RPL")
        ).user();
        lecturer2 = masterDataUseCase.createLecturer(
                admin, new MasterDataUseCase.LecturerForm("0401018802", "Budi Santoso", null, "AI")
        ).user();
        student1 = masterDataUseCase.createStudent(
                admin, new MasterDataUseCase.StudentForm("ifs25001", "11S25001", "=Nicolas", "nico@del.ac.id", "Informatika", 2025)
        ).user();
        course1 = masterDataUseCase.createCourse(
                admin, new MasterDataUseCase.CourseForm("IF101", "PBO", 3, 1, lecturer1.id())
        );

        gradingUseCase = new GradingUseCase(
                repos.enrollments, repos.courses, repos.students, repos.users, repos.audit,
                repos.accessPolicy(),
                (studentId, courseId) -> AssignmentAverageCalculator.calculate(
                        repos.assignments.findByCourseOrderByDue(courseId),
                        repos.submissions.findByStudentAndCourse(studentId, courseId),
                        LocalDate.now()
                )
        );
    }

    @Test
    void gradingEnforcesOwnershipBoundsAndCsvEscaping() {
        enrollmentUseCase.enroll(student1, course1.id());

        // Non-owning lecturer rejected
        assertThatThrownBy(() -> gradingUseCase.saveGrade(lecturer2, course1.id(), student1.id(), 80, 80, 80))
                .isInstanceOf(ForbiddenActionException.class);

        // Out of bounds rejected
        assertThatThrownBy(() -> gradingUseCase.saveGrade(lecturer1, course1.id(), student1.id(), 80, 105, 80))
                .isInstanceOf(DomainValidationException.class);

        // Valid grade saved: 0.3*80 + 0.3*70 + 0.4*90 = 81.0 (A-)
        gradingUseCase.saveGrade(lecturer1, course1.id(), student1.id(), 80, 70, 90);
        GradingUseCase.Transcript transcript = gradingUseCase.transcript(student1, student1.id());
        assertThat(transcript.ipk()).isCloseTo(Grade.A_MIN.weight(), Offset.offset(0.001));
        assertThat(transcript.predicate()).isEqualTo("Dengan Pujian");

        // Admin can grade an unenrolled student directly (NICO rule)
        User student2 = masterDataUseCase.createStudent(
                admin, new MasterDataUseCase.StudentForm("ifs25002", "11S25002", "Ani", null, "Informatika", 2025)
        ).user();
        gradingUseCase.saveGrade(admin, course1.id(), student2.id(), 90, 90, 90);
        assertThat(repos.enrollments.find(student2.id(), course1.id())).isPresent();

        // CSV includes UTF-8 BOM, semicolon delimiter, and neutralizes formula prefix "="
        byte[] csvBytes = gradingUseCase.exportCsv(student1, student1.id());
        String csv = new String(csvBytes, StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFF");
        assertThat(csv).contains(";").contains("'=Nicolas");
        assertThat(GradingUseCase.csvCell("+SUM(A1)")).isEqualTo("'+SUM(A1)");

        gradingUseCase.deleteGrade(lecturer1, course1.id(), student1.id());
        assertThat(repos.enrollments.find(student1.id(), course1.id())).get()
                .extracting(e -> e.graded()).isEqualTo(false);
    }

    @Test
    void classroomSubmissionAndAiGradingLifecycleHandlesSuccessFailureStaleAndDisabledAi() {
        enrollmentUseCase.enroll(student1, course1.id());

        AtomicBoolean available = new AtomicBoolean(true);
        AtomicBoolean shouldFail = new AtomicBoolean(false);
        AiGrader fakeGrader = new AiGrader() {
            @Override public boolean tersedia() { return available.get(); }
            @Override public String pesanKonfigurasi() { return "AI nonaktif"; }
            @Override public AiGradeResult nilai(Assignment a, Path berkas) {
                if (shouldFail.get()) {
                    throw new DomainValidationException("AI timeout simulasi");
                }
                return new AiGradeResult(88.5, "tinggi", "- Ketepatan: 88.5 / 100", "Bagus sekali");
            }
        };

        ClassroomUseCase classroom = new ClassroomUseCase(
                new ClassroomUseCase.CourseStores(
                        repos.materials, repos.assignments, repos.submissions,
                        repos.enrollments, repos.students, repos.users
                ),
                new ClassroomUseCase.ClassroomServices(
                        repos.accessPolicy(), repos.storage, fakeGrader,
                        repos.audit, Runnable::run, repos.tx
                )
        );

        classroom.addMaterial(lecturer1, course1.id(), new ClassroomUseCase.MaterialForm("Pertemuan 1", "Isi materi"), null);
        Assignment asg = classroom.addAssignment(
                lecturer1, course1.id(),
                new ClassroomUseCase.AssignmentForm("Tugas 1", "Kerjakan", LocalDate.now().plusDays(5), "Ketepatan 100"),
                null
        );

        // 1) Available AI -> synchronous executor turns SEDANG -> DRAFT_AI
        Submission sub = classroom.submitAssignment(student1, asg.id(), textUpload("jawaban.txt", "kode saya"));
        Submission afterAi = repos.submissions.findById(sub.id()).orElseThrow();
        assertThat(afterAi.status()).isEqualTo(SubmissionStatus.DRAFT_AI);
        assertThat(afterAi.aiScore()).isEqualTo(88.5);

        // Student view masks AI score until approved
        ClassroomUseCase.ClassroomDetail studentDetail = classroom.detail(student1, course1.id());
        assertThat(studentDetail.studentAssignments().get(0).finalScore()).isNull();

        // 2) Stale attempt check: simulate old attempt result arriving after attempt incremented
        Submission newer = repos.submissions.upsertNewAttempt(asg.id(), student1.id(),
                repos.storage.saveSubmission(asg.id(), student1.id(), "v2.txt",
                        new ByteArrayInputStream("v2".getBytes(StandardCharsets.UTF_8)), 2),
                SubmissionStatus.SEDANG);
        boolean appliedStale = repos.submissions.markAiResult(newer.id(), 1, new AiGradeResult(10, "rendah", "", ""));
        assertThat(appliedStale).isFalse();

        // 3) Attempting gradeWithAi while SEDANG is rejected; submitting with failing AI -> GAGAL, manual approve works -> FINAL
        assertThatThrownBy(() -> classroom.gradeWithAi(lecturer1, newer.id()))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("sedang menilai");
        shouldFail.set(true);
        Submission failedSub = classroom.submitAssignment(student1, asg.id(), textUpload("v2-fail.txt", "kode gagal"));
        assertThat(repos.submissions.findById(failedSub.id())).get()
                .extracting(Submission::status).isEqualTo(SubmissionStatus.GAGAL);

        classroom.approveGrade(lecturer1, failedSub.id(), 85.0, "Nilai manual disetujui");
        assertThat(repos.submissions.findById(failedSub.id())).get()
                .extracting(Submission::status).isEqualTo(SubmissionStatus.FINAL);
        assertThat(classroom.assignmentAverage(student1.id(), course1.id())).hasValue(85.0);

        assertThatThrownBy(() -> classroom.submitAssignment(student1, asg.id(), textUpload("v3.txt", "terlambat")))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("dinilai dosen");

        // 4) Disabled AI -> BELUM without calling AI, gradeAllWithAi rejects
        Assignment asg2 = classroom.addAssignment(
                lecturer1, course1.id(),
                new ClassroomUseCase.AssignmentForm("Tugas 2", "Manual", LocalDate.now().plusDays(2), ""),
                null
        );
        available.set(false);
        Submission sub2 = classroom.submitAssignment(student1, asg2.id(), textUpload("t2.txt", "isi"));
        assertThat(sub2.status()).isEqualTo(SubmissionStatus.BELUM);

        // Enable AI and run gradeAllWithAi -> transitions BELUM -> DRAFT_AI
        shouldFail.set(false);
        available.set(true);
        int started = classroom.gradeAllWithAi(lecturer1, asg2.id());
        assertThat(started).isEqualTo(1);
        assertThat(repos.submissions.findById(sub2.id())).get()
                .extracting(Submission::status).isEqualTo(SubmissionStatus.DRAFT_AI);
    }

    private static UploadedFile textUpload(String name, String body) {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        return new UploadedFile(name, bytes.length, () -> new ByteArrayInputStream(bytes));
    }
}
