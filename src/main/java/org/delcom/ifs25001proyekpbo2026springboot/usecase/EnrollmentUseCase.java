package org.delcom.ifs25001proyekpbo2026springboot.usecase;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ForbiddenActionException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ResourceNotFoundException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AuditLog;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Enrollment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Schedule;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AuditLogRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.CourseRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.EnrollmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.ScheduleRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.TransactionRunner;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.GradeCalculator;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

public class EnrollmentUseCase {
    public record CourseItem(
            Course course,
            String lecturerName,
            List<Schedule> schedules,
            boolean enrolled,
            boolean graded
    ) {
    }

    public record CourseCatalog(
            int activeCredits,
            int maxCredits,
            Map<Integer, List<CourseItem>> bySemester
    ) {
    }

    private final EnrollmentRepository enrollmentRepository;
    private final CourseRepository courseRepository;
    private final ScheduleRepository scheduleRepository;
    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;
    private final TransactionRunner transactionRunner;

    public EnrollmentUseCase(
            EnrollmentRepository enrollmentRepository,
            CourseRepository courseRepository,
            ScheduleRepository scheduleRepository,
            UserRepository userRepository,
            AuditLogRepository auditLogRepository,
            TransactionRunner transactionRunner
    ) {
        this.enrollmentRepository = Objects.requireNonNull(enrollmentRepository);
        this.courseRepository = Objects.requireNonNull(courseRepository);
        this.scheduleRepository = Objects.requireNonNull(scheduleRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.auditLogRepository = Objects.requireNonNull(auditLogRepository);
        this.transactionRunner = Objects.requireNonNull(transactionRunner);
    }

    public CourseCatalog catalogFor(User student) {
        requireStudent(student);
        List<Course> allCourses = courseRepository.findAllOrdered();
        Map<Long, Course> coursesById = allCourses.stream().collect(Collectors.toMap(Course::id, c -> c));
        List<Enrollment> mine = enrollmentRepository.findByStudent(student.id());
        Map<Long, Enrollment> myMap = mine.stream().collect(Collectors.toMap(Enrollment::courseId, e -> e));

        Map<Long, String> lecturerNames = userRepository.findAllOrderByCreatedAtDesc().stream()
                .collect(Collectors.toMap(User::id, User::displayName, (a, b) -> a));
        Map<Long, List<Schedule>> schedulesByCourse = scheduleRepository.findAllOrdered().stream()
                .collect(Collectors.groupingBy(Schedule::courseId));

        Map<Integer, List<CourseItem>> bySemester = new LinkedHashMap<>();
        for (Course c : allCourses) {
            Enrollment e = myMap.get(c.id());
            CourseItem item = new CourseItem(
                    c,
                    lecturerNames.getOrDefault(c.lecturerUserId(), "-"),
                    schedulesByCourse.getOrDefault(c.id(), List.of()),
                    e != null,
                    e != null && e.graded()
            );
            bySemester.computeIfAbsent(c.semester(), k -> new java.util.ArrayList<>()).add(item);
        }

        int active = GradeCalculator.activeCredits(mine, coursesById);
        return new CourseCatalog(active, GradeCalculator.MAX_CREDITS, bySemester);
    }

    public void enroll(User student, Long courseId) {
        requireStudent(student);
        transactionRunner.inTransaction(() -> {
            Course course = courseRepository.findById(courseId)
                    .orElseThrow(() -> new ResourceNotFoundException("Mata kuliah tidak ditemukan."));
            if (enrollmentRepository.find(student.id(), courseId).isPresent()) {
                throw new DomainValidationException("Mata kuliah ini sudah Anda ambil.");
            }
            Map<Long, Course> coursesById = courseRepository.findAllOrdered().stream()
                    .collect(Collectors.toMap(Course::id, c -> c));
            int active = GradeCalculator.activeCredits(enrollmentRepository.findByStudent(student.id()), coursesById);
            if (active + course.credits() > GradeCalculator.MAX_CREDITS) {
                throw new DomainValidationException("Batas SKS KRS " + GradeCalculator.MAX_CREDITS + " terlampaui.");
            }
            enrollmentRepository.save(Enrollment.taken(student.id(), courseId));
            auditLogRepository.append(AuditLog.of(
                    "ENROLL", student.username(), student.role().name(),
                    "Enrollment", course.code(), "Mengambil mata kuliah " + course.code()
            ));
        });
    }

    public void drop(User student, Long courseId) {
        requireStudent(student);
        transactionRunner.inTransaction(() -> {
            Course course = courseRepository.findById(courseId)
                    .orElseThrow(() -> new ResourceNotFoundException("Mata kuliah tidak ditemukan."));
            Enrollment enrollment = enrollmentRepository.find(student.id(), courseId)
                    .orElseThrow(() -> new DomainValidationException("Mata kuliah belum diambil."));
            if (enrollment.graded()) {
                throw new DomainValidationException("Mata kuliah yang sudah dinilai tidak dapat dibatalkan.");
            }
            enrollmentRepository.delete(student.id(), courseId);
            auditLogRepository.append(AuditLog.of(
                    "ENROLL_DROP", student.username(), student.role().name(),
                    "Enrollment", course.code(), "Membatalkan mata kuliah " + course.code()
            ));
        });
    }

    private static void requireStudent(User actor) {
        if (actor == null || actor.role() != Role.MAHASISWA) {
            throw new ForbiddenActionException("Fitur KRS hanya tersedia untuk mahasiswa.");
        }
    }
}
