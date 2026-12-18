package org.delcom.ifs25001proyekpbo2026springboot.usecase;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ForbiddenActionException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ResourceNotFoundException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AiGradeResult;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Assignment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AuditLog;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Material;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StoredFile;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Student;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Submission;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SubmissionStatus;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.UploadedFile;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AiGrader;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AssignmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AuditLogRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.EnrollmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.FileStorage;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.MaterialRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.SubmissionRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.TransactionRunner;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.AssignmentAverageCalculator;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.CourseAccessPolicy;

import java.io.InputStream;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.stream.Collectors;

public class ClassroomUseCase {
    private static final ZoneId JAKARTA_ZONE = ZoneId.of("Asia/Jakarta");
    private static final String MSG_ASSIGNMENT_NOT_FOUND = "Tugas tidak ditemukan.";
    private static final String ENTITY_SUBMISSION = "Submission";
    private static final String MSG_SUBMISSION_NOT_FOUND = "Pengumpulan tugas tidak ditemukan.";
    private static final String MSG_FILE_NOT_FOUND = "Berkas tidak ditemukan.";

    public record CourseStores(
            MaterialRepository materials,
            AssignmentRepository assignments,
            SubmissionRepository submissions,
            EnrollmentRepository enrollments,
            StudentRepository students,
            UserRepository users
    ) {
    }

    public record ClassroomServices(
            CourseAccessPolicy accessPolicy,
            FileStorage fileStorage,
            AiGrader aiGrader,
            AuditLogRepository audit,
            Executor aiExecutor,
            TransactionRunner tx
    ) {
    }

    public record MaterialForm(String title, String content) {
    }

    public record AssignmentForm(String title, String description, LocalDate dueDate, String rubric) {
    }

    public record CourseCard(
            Course course,
            String lecturerName,
            long participantCount,
            Material latestMaterial,
            Assignment latestAssignment
    ) {
    }

    public record StudentAssignmentItem(
            Assignment assignment,
            boolean overdue,
            boolean lateSubmitted,
            SubmissionStatus status,
            Double finalScore,
            String finalFeedback,
            String submittedFileName,
            Instant submittedAt
    ) {
    }

    public record ParticipantItem(String nim, String displayName, String email) {
    }

    public record ClassroomDetail(
            Course course,
            String lecturerName,
            List<Material> materials,
            List<Assignment> assignments,
            List<StudentAssignmentItem> studentAssignments,
            List<ParticipantItem> participants
    ) {
    }

    public record SubmissionRow(
            Submission submission,
            String nim,
            String studentName,
            boolean late
    ) {
    }

    public record SubmissionReview(
            Course course,
            Assignment assignment,
            Submission submission,
            String nim,
            String studentName,
            boolean late
    ) {
    }

    public record AuthorizedDownload(Path path, String originalName) {
    }

    private final CourseAccessPolicy accessPolicy;
    private final MaterialRepository materialRepository;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final StudentRepository studentRepository;
    private final UserRepository userRepository;
    private final FileStorage fileStorage;
    private final AiGrader aiGrader;
    private final AuditLogRepository auditLogRepository;
    private final Executor aiExecutor;
    private final TransactionRunner transactionRunner;

    public ClassroomUseCase(CourseStores stores, ClassroomServices services) {
        this.accessPolicy = Objects.requireNonNull(services.accessPolicy());
        this.materialRepository = Objects.requireNonNull(stores.materials());
        this.assignmentRepository = Objects.requireNonNull(stores.assignments());
        this.submissionRepository = Objects.requireNonNull(stores.submissions());
        this.enrollmentRepository = Objects.requireNonNull(stores.enrollments());
        this.studentRepository = Objects.requireNonNull(stores.students());
        this.userRepository = Objects.requireNonNull(stores.users());
        this.fileStorage = Objects.requireNonNull(services.fileStorage());
        this.aiGrader = Objects.requireNonNull(services.aiGrader());
        this.auditLogRepository = Objects.requireNonNull(services.audit());
        this.aiExecutor = Objects.requireNonNull(services.aiExecutor());
        this.transactionRunner = Objects.requireNonNull(services.tx());
    }

    public boolean aiAvailable() {
        return aiGrader.tersedia();
    }

    public List<CourseCard> myCourses(User actor) {
        List<Course> courses = accessPolicy.coursesFor(actor);
        if (courses.isEmpty()) {
            return List.of();
        }
        List<Long> courseIds = courses.stream().map(Course::id).toList();
        Map<Long, String> userNames = userRepository.findAllOrderByCreatedAtDesc().stream()
                .collect(Collectors.toMap(User::id, User::displayName, (a, b) -> a));
        Map<Long, Long> counts = enrollmentRepository.countByCourseIds();

        Map<Long, List<Material>> matsByCourse = materialRepository.findByCourseIdsNewestFirst(courseIds).stream()
                .collect(Collectors.groupingBy(Material::courseId));
        Map<Long, List<Assignment>> assignsByCourse = assignmentRepository.findByCourseIdsOrderByDue(courseIds).stream()
                .collect(Collectors.groupingBy(Assignment::courseId));

        return courses.stream().map(c -> {
            List<Material> mats = matsByCourse.getOrDefault(c.id(), List.of());
            List<Assignment> assigns = assignsByCourse.getOrDefault(c.id(), List.of());
            return new CourseCard(
                    c,
                    userNames.getOrDefault(c.lecturerUserId(), "-"),
                    counts.getOrDefault(c.id(), 0L),
                    mats.isEmpty() ? null : mats.get(0),
                    assigns.isEmpty() ? null : assigns.get(assigns.size() - 1)
            );
        }).toList();
    }

    public ClassroomDetail detail(User actor, Long courseId) {
        Course course = accessPolicy.check(actor, courseId);
        String lecturerName = userRepository.findById(course.lecturerUserId())
                .map(User::displayName).orElse("-");
        List<Material> materials = materialRepository.findByCourseNewestFirst(courseId);
        List<Assignment> assignments = assignmentRepository.findByCourseOrderByDue(courseId);

        List<StudentAssignmentItem> studentItems = actor.role() == Role.MAHASISWA
                ? buildStudentAssignmentItems(actor.id(), courseId, assignments)
                : List.of();
        List<ParticipantItem> participants = actor.role() != Role.MAHASISWA
                ? buildParticipantItems(courseId)
                : List.of();

        return new ClassroomDetail(course, lecturerName, materials, assignments, studentItems, participants);
    }

    private List<StudentAssignmentItem> buildStudentAssignmentItems(
            Long studentUserId,
            Long courseId,
            List<Assignment> assignments
    ) {
        Map<Long, Submission> mySubs = submissionRepository.findByStudentAndCourse(studentUserId, courseId).stream()
                .collect(Collectors.toMap(Submission::assignmentId, s -> s, (a, b) -> a));
        LocalDate today = LocalDate.now(JAKARTA_ZONE);
        return assignments.stream().map(a -> toStudentAssignmentItem(a, mySubs.get(a.id()), today)).toList();
    }

    private static StudentAssignmentItem toStudentAssignmentItem(Assignment a, Submission s, LocalDate today) {
        boolean overdue = a.dueDate().isBefore(today);
        if (s == null) {
            return new StudentAssignmentItem(a, overdue, false, SubmissionStatus.BELUM, null, null, null, null);
        }
        boolean lateSubmitted = s.submittedAt().atZone(JAKARTA_ZONE).toLocalDate().isAfter(a.dueDate());
        // Mahasiswa tidak pernah melihat skor/umpan balik AI sebelum disetujui dosen (FINAL).
        Double visibleScore = s.isFinal() ? s.finalScore() : null;
        String visibleFeedback = s.isFinal() ? s.finalFeedback() : null;
        return new StudentAssignmentItem(
                a, overdue, lateSubmitted, s.status(), visibleScore, visibleFeedback,
                s.fileOriginalName(), s.submittedAt()
        );
    }

    private List<ParticipantItem> buildParticipantItems(Long courseId) {
        Map<Long, User> usersById = userRepository.findAllOrderByCreatedAtDesc().stream()
                .collect(Collectors.toMap(User::id, u -> u, (a, b) -> a));
        Map<Long, Student> studentsById = studentRepository.findAllOrderByNim().stream()
                .collect(Collectors.toMap(Student::userId, s -> s));
        return enrollmentRepository.findByCourse(courseId).stream()
                .map(e -> toParticipantItem(studentsById.get(e.studentUserId()), usersById.get(e.studentUserId())))
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(ParticipantItem::nim))
                .toList();
    }

    private static ParticipantItem toParticipantItem(Student st, User u) {
        if (st == null || u == null) {
            return null;
        }
        return new ParticipantItem(st.nim(), u.displayName(), u.email() != null ? u.email() : "-");
    }

    public Material addMaterial(User actor, Long courseId, MaterialForm form, UploadedFile file) {
        requireTeacher(actor, "Hanya dosen atau admin yang dapat menambahkan materi.");
        Course course = accessPolicy.check(actor, courseId);
        StoredFile stored = storeOptional("materials", file);
        Material saved = materialRepository.save(new Material(
                null,
                courseId,
                form.title(),
                form.content(),
                actor.username(),
                stored != null ? stored.originalName() : null,
                stored != null ? stored.storageKey() : null,
                Instant.now()
        ));
        auditLogRepository.append(AuditLog.of(
                "MATERIAL_CREATE", actor.username(), actor.role().name(),
                "Material", String.valueOf(saved.id()),
                "Menambahkan materi pada " + course.code()
        ));
        return saved;
    }

    public Assignment addAssignment(User actor, Long courseId, AssignmentForm form, UploadedFile file) {
        requireTeacher(actor, "Hanya dosen atau admin yang dapat menambahkan tugas.");
        Course course = accessPolicy.check(actor, courseId);
        StoredFile stored = storeOptional("assignments", file);
        Assignment saved = assignmentRepository.save(new Assignment(
                null,
                courseId,
                form.title(),
                form.description(),
                form.dueDate(),
                form.rubric(),
                stored != null ? stored.originalName() : null,
                stored != null ? stored.storageKey() : null,
                Instant.now()
        ));
        auditLogRepository.append(AuditLog.of(
                "ASSIGNMENT_CREATE", actor.username(), actor.role().name(),
                "Assignment", String.valueOf(saved.id()),
                "Menambahkan tugas pada " + course.code()
        ));
        return saved;
    }

    public Submission submitAssignment(User student, Long assignmentId, UploadedFile file) {
        if (student == null || student.role() != Role.MAHASISWA) {
            throw new ForbiddenActionException("Hanya mahasiswa yang dapat mengumpulkan tugas.");
        }
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException(MSG_ASSIGNMENT_NOT_FOUND));
        Course course = accessPolicy.check(student, assignment.courseId());
        if (file == null || file.size() <= 0) {
            throw new DomainValidationException("Pilih berkas tugas terlebih dahulu.");
        }

        Submission existing = submissionRepository.findByAssignmentAndStudent(assignmentId, student.id()).orElse(null);
        if (existing != null && existing.isFinal()) {
            throw new DomainValidationException("Tugas ini sudah dinilai dosen, sehingga tidak dapat dikumpulkan ulang.");
        }

        StoredFile stored;
        try (InputStream in = file.content().get()) {
            stored = fileStorage.saveSubmission(assignmentId, student.id(), file.originalName(), in, file.size());
        } catch (DomainValidationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DomainValidationException("Gagal membaca berkas tugas.");
        }

        SubmissionStatus initial = aiGrader.tersedia() ? SubmissionStatus.SEDANG : SubmissionStatus.BELUM;
        Submission saved = transactionRunner.inTransaction(() -> {
            Submission sub = submissionRepository.upsertNewAttempt(assignmentId, student.id(), stored, initial);
            auditLogRepository.append(AuditLog.of(
                    "SUBMISSION_UPLOAD", student.username(), student.role().name(),
                    ENTITY_SUBMISSION, String.valueOf(sub.id()),
                    "Mengumpulkan tugas pada " + course.code()
            ));
            return sub;
        });

        if (existing != null && !existing.fileKey().equals(stored.storageKey())) {
            fileStorage.delete(existing.fileKey());
        }

        if (initial == SubmissionStatus.SEDANG) {
            dispatchAiGrading(student, assignment, saved);
        }
        return saved;
    }

    public List<SubmissionRow> listSubmissions(User actor, Long assignmentId) {
        requireTeacher(actor, "Hanya dosen atau admin yang dapat melihat pengumpulan tugas.");
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException(MSG_ASSIGNMENT_NOT_FOUND));
        accessPolicy.check(actor, assignment.courseId());

        Map<Long, User> usersById = userRepository.findAllOrderByCreatedAtDesc().stream()
                .collect(Collectors.toMap(User::id, u -> u, (a, b) -> a));
        Map<Long, Student> studentsById = studentRepository.findAllOrderByNim().stream()
                .collect(Collectors.toMap(Student::userId, s -> s));

        List<SubmissionRow> rows = new ArrayList<>();
        for (Submission s : submissionRepository.findByAssignment(assignmentId)) {
            User u = usersById.get(s.studentUserId());
            Student st = studentsById.get(s.studentUserId());
            boolean late = s.submittedAt().atZone(JAKARTA_ZONE).toLocalDate().isAfter(assignment.dueDate());
            rows.add(new SubmissionRow(
                    s,
                    st != null ? st.nim() : "-",
                    u != null ? u.displayName() : "-",
                    late
            ));
        }
        return rows;
    }

    public SubmissionReview submissionDetail(User actor, Long assignmentId, Long submissionId) {
        requireTeacher(actor, "Hanya dosen atau admin yang dapat meninjau pengumpulan.");
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException(MSG_ASSIGNMENT_NOT_FOUND));
        Course course = accessPolicy.check(actor, assignment.courseId());
        Submission sub = submissionRepository.findById(submissionId)
                .filter(s -> Objects.equals(s.assignmentId(), assignmentId))
                .orElseThrow(() -> new ResourceNotFoundException(MSG_SUBMISSION_NOT_FOUND));

        User u = userRepository.findById(sub.studentUserId()).orElse(null);
        Student st = studentRepository.findByUserId(sub.studentUserId()).orElse(null);
        boolean late = sub.submittedAt().atZone(JAKARTA_ZONE).toLocalDate().isAfter(assignment.dueDate());
        return new SubmissionReview(
                course, assignment, sub,
                st != null ? st.nim() : "-",
                u != null ? u.displayName() : "-",
                late
        );
    }

    public void gradeWithAi(User actor, Long submissionId) {
        requireTeacher(actor, "Hanya dosen atau admin yang dapat menilai tugas.");
        if (!aiGrader.tersedia()) {
            throw new DomainValidationException(aiGrader.pesanKonfigurasi());
        }
        Submission sub = submissionRepository.findById(submissionId)
                .orElseThrow(() -> new ResourceNotFoundException(MSG_SUBMISSION_NOT_FOUND));
        Assignment assignment = assignmentRepository.findById(sub.assignmentId())
                .orElseThrow(() -> new ResourceNotFoundException(MSG_ASSIGNMENT_NOT_FOUND));
        accessPolicy.check(actor, assignment.courseId());

        if (sub.status() == SubmissionStatus.SEDANG) {
            throw new DomainValidationException("AI sedang menilai berkas ini.");
        }
        if (sub.isFinal()) {
            throw new DomainValidationException("Nilai sudah disetujui. Ubah melalui halaman Tinjau & Nilai.");
        }
        submissionRepository.markGrading(sub.id());
        auditLogRepository.append(AuditLog.of(
                "SUBMISSION_AI_REQUEST", actor.username(), actor.role().name(),
                ENTITY_SUBMISSION, String.valueOf(sub.id()),
                "Memulai penilaian AI untuk pengumpulan #" + sub.id()
        ));
        dispatchAiGrading(actor, assignment, new Submission(
                sub.id(), sub.assignmentId(), sub.studentUserId(), sub.fileOriginalName(), sub.fileKey(),
                sub.submittedAt(), sub.attempt(), SubmissionStatus.SEDANG,
                null, null, null, null, null, null, null, null, null, null
        ));
    }

    public int gradeAllWithAi(User actor, Long assignmentId) {
        requireTeacher(actor, "Hanya dosen atau admin yang dapat menilai tugas.");
        if (!aiGrader.tersedia()) {
            throw new DomainValidationException(aiGrader.pesanKonfigurasi());
        }
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException(MSG_ASSIGNMENT_NOT_FOUND));
        accessPolicy.check(actor, assignment.courseId());

        int count = 0;
        for (Submission sub : submissionRepository.findByAssignment(assignmentId)) {
            if (sub.status() == SubmissionStatus.BELUM || sub.status() == SubmissionStatus.GAGAL) {
                submissionRepository.markGrading(sub.id());
                dispatchAiGrading(actor, assignment, new Submission(
                        sub.id(), sub.assignmentId(), sub.studentUserId(), sub.fileOriginalName(), sub.fileKey(),
                        sub.submittedAt(), sub.attempt(), SubmissionStatus.SEDANG,
                        null, null, null, null, null, null, null, null, null, null
                ));
                count++;
            }
        }
        if (count > 0) {
            auditLogRepository.append(AuditLog.of(
                    "SUBMISSION_AI_REQUEST", actor.username(), actor.role().name(),
                    "Assignment", String.valueOf(assignmentId),
                    "Memulai penilaian AI massal (" + count + " berkas)"
            ));
        }
        return count;
    }

    public void approveGrade(User actor, Long submissionId, double score, String feedback) {
        requireTeacher(actor, "Hanya dosen atau admin yang dapat menyetujui nilai.");
        Submission sub = submissionRepository.findById(submissionId)
                .orElseThrow(() -> new ResourceNotFoundException(MSG_SUBMISSION_NOT_FOUND));
        Assignment assignment = assignmentRepository.findById(sub.assignmentId())
                .orElseThrow(() -> new ResourceNotFoundException(MSG_ASSIGNMENT_NOT_FOUND));
        accessPolicy.check(actor, assignment.courseId());

        if (sub.status() == SubmissionStatus.SEDANG) {
            throw new DomainValidationException("AI sedang menilai berkas ini. Tunggu hingga selesai.");
        }
        if (Double.isNaN(score) || score < 0 || score > 100) {
            throw new DomainValidationException("Nilai harus di antara 0 sampai 100.");
        }
        double rounded = Math.round(score * 10.0) / 10.0;
        String safeFeedback = feedback == null ? "" : feedback.trim();
        submissionRepository.approve(sub.id(), rounded, safeFeedback, actor.username());
        auditLogRepository.append(AuditLog.of(
                "SUBMISSION_APPROVE", actor.username(), actor.role().name(),
                ENTITY_SUBMISSION, String.valueOf(sub.id()),
                "Menyetujui nilai tugas #" + sub.id()
        ));
    }

    public OptionalDouble assignmentAverage(Long studentUserId, Long courseId) {
        List<Assignment> assignments = assignmentRepository.findByCourseOrderByDue(courseId);
        List<Submission> submissions = submissionRepository.findByStudentAndCourse(studentUserId, courseId);
        return AssignmentAverageCalculator.calculate(assignments, submissions, LocalDate.now(JAKARTA_ZONE));
    }

    public AuthorizedDownload authorizeFileDownload(User actor, String kind, Long id) {
        if ("materi".equalsIgnoreCase(kind)) {
            Material m = materialRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException(MSG_FILE_NOT_FOUND));
            ensureAccessAsNotFound(actor, m.courseId());
            if (!m.hasFile()) {
                throw new ResourceNotFoundException(MSG_FILE_NOT_FOUND);
            }
            return new AuthorizedDownload(fileStorage.resolve(m.fileKey()), m.fileOriginalName());
        }
        if ("tugas".equalsIgnoreCase(kind)) {
            Assignment a = assignmentRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException(MSG_FILE_NOT_FOUND));
            ensureAccessAsNotFound(actor, a.courseId());
            if (!a.hasFile()) {
                throw new ResourceNotFoundException(MSG_FILE_NOT_FOUND);
            }
            return new AuthorizedDownload(fileStorage.resolve(a.fileKey()), a.fileOriginalName());
        }
        if ("pengumpulan".equalsIgnoreCase(kind)) {
            Submission s = submissionRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException(MSG_FILE_NOT_FOUND));
            Assignment a = assignmentRepository.findById(s.assignmentId())
                    .orElseThrow(() -> new ResourceNotFoundException(MSG_FILE_NOT_FOUND));
            if (actor.role() == Role.MAHASISWA) {
                if (!Objects.equals(s.studentUserId(), actor.id())) {
                    throw new ResourceNotFoundException(MSG_FILE_NOT_FOUND);
                }
            } else {
                ensureAccessAsNotFound(actor, a.courseId());
            }
            return new AuthorizedDownload(fileStorage.resolve(s.fileKey()), s.fileOriginalName());
        }
        throw new ResourceNotFoundException(MSG_FILE_NOT_FOUND);
    }

    private void ensureAccessAsNotFound(User actor, Long courseId) {
        try {
            accessPolicy.check(actor, courseId);
        } catch (ForbiddenActionException ex) {
            throw new ResourceNotFoundException(MSG_FILE_NOT_FOUND);
        }
    }

    private void dispatchAiGrading(User actor, Assignment assignment, Submission submission) {
        try {
            aiExecutor.execute(() -> {
                try {
                    Path filePath = fileStorage.resolve(submission.fileKey());
                    AiGradeResult result = aiGrader.nilai(assignment, filePath);
                    boolean applied = submissionRepository.markAiResult(submission.id(), submission.attempt(), result);
                    if (applied) {
                        auditLogRepository.append(AuditLog.of(
                                "SUBMISSION_AI_DONE", actor.username(), actor.role().name(),
                                ENTITY_SUBMISSION, String.valueOf(submission.id()),
                                "Draf penilaian AI selesai untuk #" + submission.id()
                        ));
                    }
                } catch (DomainValidationException ex) {
                    boolean marked = submissionRepository.markAiFailed(submission.id(), submission.attempt(), ex.getMessage());
                    if (marked) {
                        auditLogRepository.append(AuditLog.of(
                                "SUBMISSION_AI_FAILED", actor.username(), actor.role().name(),
                                ENTITY_SUBMISSION, String.valueOf(submission.id()),
                                "Penilaian AI gagal pada #" + submission.id()
                        ));
                    }
                } catch (Exception ex) {
                    submissionRepository.markAiFailed(submission.id(), submission.attempt(), "Kesalahan saat memproses penilaian AI.");
                }
            });
        } catch (RejectedExecutionException ex) {
            submissionRepository.markAiFailed(submission.id(), submission.attempt(), "Antrean AI penuh, coba lagi.");
        }
    }

    private StoredFile storeOptional(String category, UploadedFile file) {
        if (file == null || file.size() <= 0) {
            return null;
        }
        try (InputStream in = file.content().get()) {
            return fileStorage.saveAttachment(category, file.originalName(), in, file.size());
        } catch (DomainValidationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DomainValidationException("Gagal membaca berkas lampiran.");
        }
    }

    private static void requireTeacher(User actor, String message) {
        if (actor == null || actor.role() == Role.MAHASISWA) {
            throw new ForbiddenActionException(message);
        }
    }
}
