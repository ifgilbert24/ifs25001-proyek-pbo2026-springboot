package org.delcom.ifs25001proyekpbo2026springboot.usecase;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Assignment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.DashboardSummary;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Enrollment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Lecturer;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Material;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Schedule;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Student;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Submission;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SubmissionStatus;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AssignmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AuditLogRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.CourseRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.EnrollmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.LecturerRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.MaterialRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.ScheduleRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.SubmissionRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.GradeCalculator;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public class DashboardUseCase {
    private static final Duration CACHE_TTL = Duration.ofSeconds(30);
    private static final ZoneId JAKARTA_ZONE = ZoneId.of("Asia/Jakarta");

    private record CachedSummary(DashboardSummary summary, Instant expiresAt) {
    }

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final LecturerRepository lecturerRepository;
    private final CourseRepository courseRepository;
    private final ScheduleRepository scheduleRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final MaterialRepository materialRepository;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final AuditLogRepository auditLogRepository;
    private final ConcurrentHashMap<String, CachedSummary> cache = new ConcurrentHashMap<>();

    public DashboardUseCase(
            UserRepository userRepository,
            StudentRepository studentRepository,
            LecturerRepository lecturerRepository,
            CourseRepository courseRepository,
            ScheduleRepository scheduleRepository,
            EnrollmentRepository enrollmentRepository,
            MaterialRepository materialRepository,
            AssignmentRepository assignmentRepository,
            SubmissionRepository submissionRepository,
            AuditLogRepository auditLogRepository
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.studentRepository = Objects.requireNonNull(studentRepository);
        this.lecturerRepository = Objects.requireNonNull(lecturerRepository);
        this.courseRepository = Objects.requireNonNull(courseRepository);
        this.scheduleRepository = Objects.requireNonNull(scheduleRepository);
        this.enrollmentRepository = Objects.requireNonNull(enrollmentRepository);
        this.materialRepository = Objects.requireNonNull(materialRepository);
        this.assignmentRepository = Objects.requireNonNull(assignmentRepository);
        this.submissionRepository = Objects.requireNonNull(submissionRepository);
        this.auditLogRepository = Objects.requireNonNull(auditLogRepository);
    }

    public DashboardSummary getDashboard(User actor, boolean forceRefresh) {
        String key = actor.role().name() + ":" + actor.id();
        Instant now = Instant.now();
        if (!forceRefresh) {
            CachedSummary cached = cache.get(key);
            if (cached != null && now.isBefore(cached.expiresAt())) {
                return cached.summary();
            }
        }
        DashboardSummary fresh = compute(actor);
        cache.put(key, new CachedSummary(fresh, now.plus(CACHE_TTL)));
        return fresh;
    }

    public void invalidateAll() {
        cache.clear();
    }

    private DashboardSummary compute(User actor) {
        if (actor.role() == Role.MAHASISWA) {
            return new DashboardSummary(Role.MAHASISWA, buildStudentDashboard(actor), null, null);
        }
        if (actor.role() == Role.DOSEN) {
            return new DashboardSummary(Role.DOSEN, null, buildLecturerDashboard(actor), null);
        }
        return new DashboardSummary(Role.ADMIN, null, null, buildAdminDashboard());
    }

    private DashboardSummary.StudentDashboard buildStudentDashboard(User actor) {
        Student student = studentRepository.findByUserId(actor.id()).orElse(null);
        List<Enrollment> enrollments = enrollmentRepository.findByStudent(actor.id());
        Map<Long, Course> allCourses = courseRepository.findAllOrdered().stream()
                .collect(Collectors.toMap(Course::id, c -> c));
        Map<Long, String> userNames = userRepository.findAllOrderByCreatedAtDesc().stream()
                .collect(Collectors.toMap(User::id, User::displayName, (a, b) -> a));

        double ipk = GradeCalculator.gpa(enrollments, allCourses);
        int ringPct = (int) Math.round((Math.min(4.0, Math.max(0.0, ipk)) / 4.0) * 100.0);

        List<Long> myCourseIds = enrollments.stream().map(Enrollment::courseId).distinct().toList();
        LocalDate today = LocalDate.now(JAKARTA_ZONE);
        int todayDow = todayDayOfWeek(today.getDayOfWeek());

        List<DashboardSummary.TodayScheduleItem> todaySchedules = scheduleRepository.findByCourseIds(myCourseIds).stream()
                .filter(s -> s.dayOfWeek() == todayDow)
                .map(s -> {
                    Course c = allCourses.get(s.courseId());
                    return new DashboardSummary.TodayScheduleItem(
                            c != null ? c.code() : "-",
                            c != null ? c.name() : "-",
                            s.startTime(),
                            s.endTime(),
                            s.room(),
                            c != null ? userNames.getOrDefault(c.lecturerUserId(), "-") : "-"
                    );
                })
                .toList();

        Set<Long> submittedAssignmentIds = new HashSet<>();
        for (Long cid : myCourseIds) {
            for (Submission s : submissionRepository.findByStudentAndCourse(actor.id(), cid)) {
                submittedAssignmentIds.add(s.assignmentId());
            }
        }

        List<DashboardSummary.UpcomingAssignmentItem> upcoming = assignmentRepository.findByCourseIdsOrderByDue(myCourseIds)
                .stream()
                .limit(5)
                .map(a -> {
                    Course c = allCourses.get(a.courseId());
                    boolean submitted = submittedAssignmentIds.contains(a.id());
                    boolean overdue = !submitted && a.dueDate().isBefore(today);
                    return new DashboardSummary.UpcomingAssignmentItem(
                            a.courseId(),
                            c != null ? c.code() : "-",
                            a.title(),
                            a.dueDate(),
                            submitted,
                            overdue
                    );
                })
                .toList();

        List<DashboardSummary.RecentMaterialItem> recentMaterials = materialRepository.findByCourseIdsNewestFirst(myCourseIds)
                .stream()
                .limit(5)
                .map(m -> {
                    Course c = allCourses.get(m.courseId());
                    return new DashboardSummary.RecentMaterialItem(
                            m.courseId(),
                            c != null ? c.code() : "-",
                            m.title(),
                            m.createdAt()
                    );
                })
                .toList();

        return new DashboardSummary.StudentDashboard(
                student,
                ipk,
                GradeCalculator.predicate(ipk),
                GradeCalculator.passedCredits(enrollments, allCourses),
                GradeCalculator.activeCredits(enrollments, allCourses),
                ringPct,
                todaySchedules,
                upcoming,
                recentMaterials,
                GradeCalculator.gpaPerSemester(enrollments, allCourses)
        );
    }

    private DashboardSummary.LecturerDashboard buildLecturerDashboard(User actor) {
        Lecturer lecturer = lecturerRepository.findByUserId(actor.id()).orElse(null);
        List<Course> taughtCourses = courseRepository.findByLecturer(actor.id());
        Map<Long, Course> taughtById = taughtCourses.stream().collect(Collectors.toMap(Course::id, c -> c));
        List<Long> taughtIds = taughtCourses.stream().map(Course::id).toList();

        Map<Long, Long> countsByCourse = enrollmentRepository.countByCourseIds();
        long totalParticipants = taughtIds.stream()
                .mapToLong(id -> countsByCourse.getOrDefault(id, 0L))
                .sum();

        long pendingApproval = submissionRepository.countByStatusForLecturer(SubmissionStatus.DRAFT_AI, actor.id());
        List<Assignment> assignments = assignmentRepository.findByCourseIdsOrderByDue(taughtIds);
        LocalDate today = LocalDate.now(JAKARTA_ZONE);
        long activeAssignments = assignments.stream().filter(a -> !a.dueDate().isBefore(today)).count();

        Map<Long, String> userNames = userRepository.findAllOrderByCreatedAtDesc().stream()
                .collect(Collectors.toMap(User::id, User::displayName, (a, b) -> a));
        Map<Long, Assignment> assignmentsById = assignments.stream().collect(Collectors.toMap(Assignment::id, a -> a));

        List<Submission> recentSubs = submissionRepository.findRecentForLecturer(actor.id(), 10);
        List<DashboardSummary.PendingCheckItem> needsCheck = new ArrayList<>();
        for (Submission s : recentSubs) {
            if (s.status() == SubmissionStatus.DRAFT_AI || s.status() == SubmissionStatus.GAGAL) {
                Assignment a = assignmentsById.get(s.assignmentId());
                if (a != null) {
                    needsCheck.add(new DashboardSummary.PendingCheckItem(
                            a.courseId(),
                            a.id(),
                            s.id(),
                            a.title() + " (" + userNames.getOrDefault(s.studentUserId(), "-") + ")",
                            s.status() == SubmissionStatus.DRAFT_AI
                                    ? "Draf AI menunggu persetujuan dosen"
                                    : "Penilaian AI gagal, perlu nilai manual",
                            s.status() == SubmissionStatus.DRAFT_AI ? "info" : "danger",
                            s.status().label()
                    ));
                }
            }
        }
        for (Assignment a : assignments) {
            if (a.rubric().isBlank() && needsCheck.size() < 6) {
                needsCheck.add(new DashboardSummary.PendingCheckItem(
                        a.courseId(), a.id(), null,
                        a.title(),
                        "Tugas belum memiliki rubrik penilaian",
                        "warn", "Tanpa Rubrik"
                ));
            }
        }

        int todayDow = todayDayOfWeek(today.getDayOfWeek());
        List<DashboardSummary.TodayScheduleItem> todaySchedules = scheduleRepository.findByCourseIds(taughtIds).stream()
                .filter(s -> s.dayOfWeek() == todayDow)
                .map(s -> {
                    Course c = taughtById.get(s.courseId());
                    return new DashboardSummary.TodayScheduleItem(
                            c != null ? c.code() : "-",
                            c != null ? c.name() : "-",
                            s.startTime(),
                            s.endTime(),
                            s.room(),
                            actor.displayName()
                    );
                })
                .toList();

        List<Enrollment> taughtEnrollments = enrollmentRepository.findAll().stream()
                .filter(e -> taughtById.containsKey(e.courseId()))
                .toList();

        List<DashboardSummary.RecentSubmissionItem> recentSubmissionItems = recentSubs.stream()
                .limit(6)
                .map(s -> {
                    Assignment a = assignmentsById.get(s.assignmentId());
                    Course c = a != null ? taughtById.get(a.courseId()) : null;
                    return new DashboardSummary.RecentSubmissionItem(
                            c != null ? c.id() : null,
                            a != null ? a.id() : null,
                            s.id(),
                            c != null ? c.code() : "-",
                            a != null ? a.title() : "-",
                            userNames.getOrDefault(s.studentUserId(), "-"),
                            s.status(),
                            s.submittedAt()
                    );
                })
                .toList();

        return new DashboardSummary.LecturerDashboard(
                lecturer,
                taughtCourses.size(),
                totalParticipants,
                pendingApproval,
                activeAssignments,
                needsCheck,
                todaySchedules,
                GradeCalculator.gradeDistribution(taughtEnrollments),
                recentSubmissionItems
        );
    }

    private DashboardSummary.AdminDashboard buildAdminDashboard() {
        List<Student> students = studentRepository.findAllOrderByNim();
        List<Lecturer> lecturers = lecturerRepository.findAllOrderByNidn();
        List<Course> courses = courseRepository.findAllOrdered();
        List<Schedule> schedules = scheduleRepository.findAllOrdered();
        List<User> allUsers = userRepository.findAllOrderByCreatedAtDesc();

        Set<Long> scheduledCourseIds = schedules.stream().map(Schedule::courseId).collect(Collectors.toSet());
        Map<Long, Long> countsByCourse = enrollmentRepository.countByCourseIds();

        List<DashboardSummary.AdminCheckItem> checks = new ArrayList<>();
        long unscheduled = courses.stream().filter(c -> !scheduledCourseIds.contains(c.id())).count();
        if (unscheduled > 0) {
            checks.add(new DashboardSummary.AdminCheckItem(
                    unscheduled + " mata kuliah belum memiliki jadwal",
                    "Tambahkan slot hari, jam, dan ruang kuliah.",
                    "/jadwal"
            ));
        }
        long emptyCourses = courses.stream().filter(c -> countsByCourse.getOrDefault(c.id(), 0L) == 0L).count();
        if (emptyCourses > 0) {
            checks.add(new DashboardSummary.AdminCheckItem(
                    emptyCourses + " mata kuliah belum memiliki peserta KRS",
                    "Periksa katalog mata kuliah atau informasi KRS mahasiswa.",
                    "/matkul"
            ));
        }
        long mustChangeCount = allUsers.stream().filter(User::mustChangePassword).count();
        if (mustChangeCount > 0) {
            checks.add(new DashboardSummary.AdminCheckItem(
                    mustChangeCount + " akun masih memakai kata sandi sementara",
                    "Pengguna akan diminta mengganti kata sandi saat masuk.",
                    "/users"
            ));
        }

        return new DashboardSummary.AdminDashboard(
                students.size(),
                lecturers.size(),
                courses.size(),
                schedules.size(),
                userRepository.countActive(),
                checks,
                GradeCalculator.gradeDistribution(enrollmentRepository.findAll()),
                auditLogRepository.findRecent(10)
        );
    }

    private static int todayDayOfWeek(DayOfWeek dayOfWeek) {
        return dayOfWeek.getValue();
    }
}
