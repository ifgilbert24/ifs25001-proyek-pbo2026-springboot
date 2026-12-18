package org.delcom.ifs25001proyekpbo2026springboot.usecase;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ForbiddenActionException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ResourceNotFoundException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AuditLog;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Enrollment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Grade;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Student;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AuditLogRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.CourseRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.EnrollmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.CourseAccessPolicy;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.GradeCalculator;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

public class GradingUseCase {
    public record RosterRow(
            Long studentUserId,
            String nim,
            String studentName,
            Enrollment enrollment,
            Double suggestedAssignmentScore
    ) {
    }

    public record Roster(
            Course course,
            List<RosterRow> rows,
            List<StudentOption> enrollableStudents
    ) {
    }

    public record StudentOption(Long userId, String nim, String displayName) {
    }

    public record TranscriptRow(
            Course course,
            Enrollment enrollment,
            double finalScore,
            Grade grade
    ) {
    }

    public record SemesterBlock(int semester, double ip, List<TranscriptRow> rows) {
    }

    public record Transcript(
            User studentUser,
            Student student,
            double ipk,
            String predicate,
            int passedCredits,
            int activeCredits,
            int totalCourses,
            List<SemesterBlock> semesters,
            Map<Integer, Double> ipPerSemester
    ) {
    }

    private final EnrollmentRepository enrollmentRepository;
    private final CourseRepository courseRepository;
    private final StudentRepository studentRepository;
    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;
    private final CourseAccessPolicy accessPolicy;
    private final BiFunction<Long, Long, OptionalDouble> assignmentAverageLookup;

    public GradingUseCase(
            EnrollmentRepository enrollmentRepository,
            CourseRepository courseRepository,
            StudentRepository studentRepository,
            UserRepository userRepository,
            AuditLogRepository auditLogRepository,
            CourseAccessPolicy accessPolicy,
            BiFunction<Long, Long, OptionalDouble> assignmentAverageLookup
    ) {
        this.enrollmentRepository = Objects.requireNonNull(enrollmentRepository);
        this.courseRepository = Objects.requireNonNull(courseRepository);
        this.studentRepository = Objects.requireNonNull(studentRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.auditLogRepository = Objects.requireNonNull(auditLogRepository);
        this.accessPolicy = Objects.requireNonNull(accessPolicy);
        this.assignmentAverageLookup = Objects.requireNonNull(assignmentAverageLookup);
    }

    public List<Course> gradableCourses(User actor) {
        if (actor.role() == Role.MAHASISWA) {
            throw new ForbiddenActionException("Mahasiswa tidak dapat mengakses menu input nilai.");
        }
        return accessPolicy.coursesFor(actor);
    }

    public Roster rosterFor(User actor, Long courseId) {
        if (actor.role() == Role.MAHASISWA) {
            throw new ForbiddenActionException("Mahasiswa tidak dapat mengakses menu input nilai.");
        }
        Course course = accessPolicy.check(actor, courseId);

        Map<Long, User> usersById = userRepository.findAllOrderByCreatedAtDesc().stream()
                .collect(Collectors.toMap(User::id, u -> u, (a, b) -> a));
        Map<Long, Student> studentsByUserId = studentRepository.findAllOrderByNim().stream()
                .collect(Collectors.toMap(Student::userId, s -> s));

        List<Enrollment> enrollments = enrollmentRepository.findByCourse(courseId);
        List<RosterRow> rows = new ArrayList<>();
        for (Enrollment e : enrollments) {
            Student s = studentsByUserId.get(e.studentUserId());
            User u = usersById.get(e.studentUserId());
            if (s == null || u == null) {
                continue;
            }
            Double avgTask = null;
            if (!e.graded()) {
                OptionalDouble avg = assignmentAverageLookup.apply(s.userId(), courseId);
                if (avg.isPresent()) {
                    avgTask = Math.round(avg.getAsDouble() * 10.0) / 10.0;
                }
            }
            rows.add(new RosterRow(s.userId(), s.nim(), u.displayName(), e, avgTask));
        }
        rows.sort(Comparator.comparing(RosterRow::nim));

        List<StudentOption> enrollable = List.of();
        if (actor.role() == Role.ADMIN) {
            Set<Long> enrolledIds = enrollments.stream().map(Enrollment::studentUserId).collect(Collectors.toSet());
            enrollable = studentRepository.findAllOrderByNim().stream()
                    .filter(s -> !enrolledIds.contains(s.userId()))
                    .map(s -> {
                        User u = usersById.get(s.userId());
                        return new StudentOption(s.userId(), s.nim(), u != null ? u.displayName() : s.nim());
                    })
                    .toList();
        }
        return new Roster(course, rows, enrollable);
    }

    public void saveGrade(
            User actor,
            Long courseId,
            Long studentUserId,
            double assignmentScore,
            double midtermScore,
            double finalExamScore
    ) {
        if (actor.role() == Role.MAHASISWA) {
            throw new ForbiddenActionException("Mahasiswa tidak dapat menginput nilai.");
        }
        Course course = accessPolicy.check(actor, courseId);
        Student student = studentRepository.findByUserId(studentUserId)
                .orElseThrow(() -> new ResourceNotFoundException(MSG_STUDENT_NOT_FOUND));

        Enrollment existing = enrollmentRepository.find(studentUserId, courseId).orElse(null);
        if (existing == null && actor.role() == Role.DOSEN) {
            throw new DomainValidationException("Mahasiswa tersebut belum mengambil mata kuliah ini.");
        }

        if (existing == null) {
            Enrollment created = Enrollment.taken(studentUserId, courseId)
                    .withScores(assignmentScore, midtermScore, finalExamScore, actor.username());
            enrollmentRepository.save(created);
        } else {
            Enrollment updated = existing.withScores(assignmentScore, midtermScore, finalExamScore, actor.username());
            enrollmentRepository.update(updated);
        }

        auditLogRepository.append(AuditLog.of(
                "GRADE_SAVE", actor.username(), actor.role().name(),
                "Enrollment", course.code(),
                "Menyimpan nilai " + course.code() + " untuk NIM " + student.nim()
        ));
    }

    public void deleteGrade(User actor, Long courseId, Long studentUserId) {
        if (actor.role() == Role.MAHASISWA) {
            throw new ForbiddenActionException("Mahasiswa tidak dapat menghapus nilai.");
        }
        Course course = accessPolicy.check(actor, courseId);
        Student student = studentRepository.findByUserId(studentUserId)
                .orElseThrow(() -> new ResourceNotFoundException(MSG_STUDENT_NOT_FOUND));
        Enrollment existing = enrollmentRepository.find(studentUserId, courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Data KRS mahasiswa tidak ditemukan."));

        enrollmentRepository.update(existing.cleared());
        auditLogRepository.append(AuditLog.of(
                "GRADE_DELETE", actor.username(), actor.role().name(),
                "Enrollment", course.code(),
                "Menghapus nilai " + course.code() + " untuk NIM " + student.nim()
        ));
    }

    public List<StudentOption> accessibleStudentsForTranscript(User actor) {
        Map<Long, User> usersById = userRepository.findAllOrderByCreatedAtDesc().stream()
                .collect(Collectors.toMap(User::id, u -> u, (a, b) -> a));
        if (actor.role() == Role.ADMIN) {
            return studentRepository.findAllOrderByNim().stream()
                    .map(s -> {
                        User u = usersById.get(s.userId());
                        return new StudentOption(s.userId(), s.nim(), u != null ? u.displayName() : s.nim());
                    })
                    .toList();
        }
        if (actor.role() == Role.DOSEN) {
            Set<Long> courseIds = courseRepository.findByLecturer(actor.id()).stream()
                    .map(Course::id).collect(Collectors.toSet());
            Set<Long> studentIds = enrollmentRepository.findAll().stream()
                    .filter(e -> courseIds.contains(e.courseId()))
                    .map(Enrollment::studentUserId)
                    .collect(Collectors.toSet());
            return studentRepository.findAllOrderByNim().stream()
                    .filter(s -> studentIds.contains(s.userId()))
                    .map(s -> {
                        User u = usersById.get(s.userId());
                        return new StudentOption(s.userId(), s.nim(), u != null ? u.displayName() : s.nim());
                    })
                    .toList();
        }
        return studentRepository.findByUserId(actor.id())
                .map(s -> List.of(new StudentOption(s.userId(), s.nim(), actor.displayName())))
                .orElse(List.of());
    }

    public Transcript transcript(User actor, Long targetStudentUserId) {
        Long resolvedStudentId = actor.role() == Role.MAHASISWA ? actor.id() : targetStudentUserId;
        if (resolvedStudentId == null) {
            throw new ResourceNotFoundException(MSG_STUDENT_NOT_FOUND);
        }
        if (actor.role() == Role.MAHASISWA && !Objects.equals(actor.id(), resolvedStudentId)) {
            throw new ForbiddenActionException("Anda tidak berhak melihat transkrip mahasiswa lain.");
        }
        User studentUser = userRepository.findById(resolvedStudentId)
                .orElseThrow(() -> new ResourceNotFoundException(MSG_STUDENT_NOT_FOUND));
        Student student = studentRepository.findByUserId(resolvedStudentId)
                .orElseThrow(() -> new ResourceNotFoundException("Data mahasiswa tidak ditemukan."));

        Map<Long, Course> coursesById = courseRepository.findAllOrdered().stream()
                .collect(Collectors.toMap(Course::id, c -> c));

        List<Enrollment> enrollments = enrollmentRepository.findByStudent(resolvedStudentId);
        if (actor.role() == Role.DOSEN) {
            enrollments = enrollments.stream()
                    .filter(e -> {
                        Course c = coursesById.get(e.courseId());
                        return c != null && Objects.equals(c.lecturerUserId(), actor.id());
                    })
                    .toList();
            if (enrollments.isEmpty()) {
                throw new ForbiddenActionException("Mahasiswa ini tidak terdaftar pada mata kuliah yang Anda ampu.");
            }
        }

        List<Enrollment> sorted = enrollments.stream()
                .filter(e -> coursesById.containsKey(e.courseId()))
                .sorted(Comparator
                        .comparingInt((Enrollment e) -> coursesById.get(e.courseId()).semester())
                        .thenComparing(e -> coursesById.get(e.courseId()).code()))
                .toList();

        Map<Integer, List<TranscriptRow>> bySem = new LinkedHashMap<>();
        for (Enrollment e : sorted) {
            Course c = coursesById.get(e.courseId());
            bySem.computeIfAbsent(c.semester(), k -> new ArrayList<>())
                    .add(new TranscriptRow(c, e, e.finalScore(), e.graded() ? e.grade() : null));
        }

        Map<Integer, Double> ipMap = GradeCalculator.gpaPerSemester(sorted, coursesById);
        List<SemesterBlock> blocks = bySem.entrySet().stream()
                .map(entry -> new SemesterBlock(
                        entry.getKey(),
                        ipMap.getOrDefault(entry.getKey(), 0.0),
                        entry.getValue()
                ))
                .toList();

        double ipk = GradeCalculator.gpa(sorted, coursesById);
        return new Transcript(
                studentUser,
                student,
                ipk,
                GradeCalculator.predicate(ipk),
                GradeCalculator.passedCredits(sorted, coursesById),
                GradeCalculator.activeCredits(sorted, coursesById),
                sorted.size(),
                blocks,
                ipMap
        );
    }

    public byte[] exportCsv(User actor, Long targetStudentUserId) {
        if (actor.role() == Role.DOSEN) {
            throw new ForbiddenActionException("Ekspor CSV transkrip hanya tersedia untuk mahasiswa atau admin.");
        }
        Transcript t = transcript(actor, targetStudentUserId);
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // UTF-8 BOM untuk Excel lokal id-ID
        sb.append("NIM;Nama;Semester;Kode;Mata Kuliah;SKS;Tugas;UTS;UAS;Nilai Akhir;Huruf;Bobot\r\n");
        for (SemesterBlock block : t.semesters()) {
            for (TranscriptRow row : block.rows()) {
                appendCsvRow(sb, t, row);
            }
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static final String MSG_STUDENT_NOT_FOUND = "Mahasiswa tidak ditemukan.";

    private static void appendCsvRow(StringBuilder sb, Transcript t, TranscriptRow row) {
        Enrollment e = row.enrollment();
        Course c = row.course();
        sb.append(csvCell(t.student().nim())).append(';')
                .append(csvCell(t.studentUser().displayName())).append(';')
                .append(c.semester()).append(';')
                .append(csvCell(c.code())).append(';')
                .append(csvCell(c.name())).append(';')
                .append(c.credits()).append(';')
                .append(formatScore(e.graded(), e.assignmentScore(), "%.1f")).append(';')
                .append(formatScore(e.graded(), e.midtermScore(), "%.1f")).append(';')
                .append(formatScore(e.graded(), e.finalExamScore(), "%.1f")).append(';')
                .append(formatScore(e.graded(), row.finalScore(), "%.2f")).append(';')
                .append(row.grade() != null ? row.grade().letter() : "-").append(';')
                .append(formatScore(row.grade() != null, row.grade() != null ? row.grade().weight() : null, "%.1f"))
                .append("\r\n");
    }

    private static String formatScore(boolean present, Double value, String pattern) {
        return (present && value != null) ? String.format(pattern, value) : "-";
    }

    public static String csvCell(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw;
        if (!value.isEmpty()) {
            char first = value.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                value = "'" + value;
            }
        }
        if (value.contains(";") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
