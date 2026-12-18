package org.delcom.ifs25001proyekpbo2026springboot.usecase;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DuplicateUsernameException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ResourceNotFoundException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AuditLog;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Enrollment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Lecturer;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Schedule;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Student;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StudyProgram;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AuditLogRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.CourseRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.EnrollmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.LecturerRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.PasswordHasher;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.ScheduleRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.TransactionRunner;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.PasswordGenerator;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.ScheduleConflictChecker;

import java.time.Instant;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public class MasterDataUseCase {
    public record StudentForm(String username, String nim, String displayName, String email, String prodi, int entryYear) {
    }

    public record LecturerForm(String nidn, String displayName, String email, String expertise) {
    }

    public record CourseForm(String code, String name, int credits, int semester, Long lecturerUserId) {
    }

    public record StudentRow(User user, Student student) {
    }

    public record LecturerRow(User user, Lecturer lecturer, long courseCount) {
    }

    public record CourseRow(Course course, String lecturerName, long participantCount) {
    }

    public record ScheduleRow(Schedule schedule, Course course, String lecturerName) {
    }

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final LecturerRepository lecturerRepository;
    private final CourseRepository courseRepository;
    private final ScheduleRepository scheduleRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final AuditLogRepository auditLogRepository;
    private final PasswordHasher passwordHasher;
    private final TransactionRunner transactionRunner;

    public MasterDataUseCase(
            UserRepository userRepository,
            StudentRepository studentRepository,
            LecturerRepository lecturerRepository,
            CourseRepository courseRepository,
            ScheduleRepository scheduleRepository,
            EnrollmentRepository enrollmentRepository,
            AuditLogRepository auditLogRepository,
            PasswordHasher passwordHasher,
            TransactionRunner transactionRunner
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.studentRepository = Objects.requireNonNull(studentRepository);
        this.lecturerRepository = Objects.requireNonNull(lecturerRepository);
        this.courseRepository = Objects.requireNonNull(courseRepository);
        this.scheduleRepository = Objects.requireNonNull(scheduleRepository);
        this.enrollmentRepository = Objects.requireNonNull(enrollmentRepository);
        this.auditLogRepository = Objects.requireNonNull(auditLogRepository);
        this.passwordHasher = Objects.requireNonNull(passwordHasher);
        this.transactionRunner = Objects.requireNonNull(transactionRunner);
    }

    // ================= Students =================
    public List<StudentRow> listStudents(User actor, String query) {
        UserAdminUseCase.requireAdmin(actor.role());
        Map<Long, User> usersById = userRepository.findAllOrderByCreatedAtDesc().stream()
                .collect(Collectors.toMap(User::id, u -> u, (a, b) -> a));
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return studentRepository.findAllOrderByNim().stream()
                .map(s -> new StudentRow(usersById.get(s.userId()), s))
                .filter(r -> r.user() != null)
                .filter(r -> needle.isEmpty()
                        || r.student().nim().toLowerCase(Locale.ROOT).contains(needle)
                        || r.user().displayName().toLowerCase(Locale.ROOT).contains(needle)
                        || r.user().username().toLowerCase(Locale.ROOT).contains(needle)
                        || r.student().studyProgram().label().toLowerCase(Locale.ROOT).contains(needle))
                .toList();
    }

    public UserAdminUseCase.CreatedUser createStudent(User actor, StudentForm form) {
        UserAdminUseCase.requireAdmin(actor.role());
        StudyProgram prodi = StudyProgram.fromText(form.prodi())
                .orElseThrow(() -> new DomainValidationException("Program studi tidak valid."));
        String username = User.normalizeUsername(form.username());
        prodi.validateUsername(username);
        String email = User.normalizeEmail(form.email());
        String displayName = User.normalizeDisplayName(form.displayName());
        Student candidate = new Student(null, form.nim(), prodi, form.entryYear(), null);

        if (userRepository.existsByUsername(username)) {
            throw new DuplicateUsernameException(username);
        }
        if (email != null && userRepository.existsByEmail(email)) {
            throw new DomainValidationException("Email tersebut sudah terdaftar pada akun lain.");
        }
        if (studentRepository.existsByNim(candidate.nim())) {
            throw new DomainValidationException("NIM '" + candidate.nim() + "' sudah terdaftar.");
        }

        String tempPassword = PasswordGenerator.generateTemporary();
        return transactionRunner.inTransaction(() -> {
            User savedUser = userRepository.save(new User(
                    null, username, email, displayName, passwordHasher.hash(tempPassword),
                    Role.MAHASISWA, true, true, null, null, null, Instant.now()
            ));
            studentRepository.save(new Student(savedUser.id(), candidate.nim(), prodi, form.entryYear(), null));
            auditLogRepository.append(AuditLog.of(
                    "STUDENT_SAVE", actor.username(), actor.role().name(),
                    "Student", candidate.nim(), "Menambahkan mahasiswa " + candidate.nim()
            ));
            return new UserAdminUseCase.CreatedUser(savedUser, tempPassword);
        });
    }

    public void updateStudent(User actor, Long userId, StudentForm form) {
        UserAdminUseCase.requireAdmin(actor.role());
        User existingUser = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Mahasiswa tidak ditemukan."));
        Student existingStudent = studentRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Data mahasiswa tidak ditemukan."));

        StudyProgram prodi = StudyProgram.fromText(form.prodi())
                .orElseThrow(() -> new DomainValidationException("Program studi tidak valid."));
        String email = User.normalizeEmail(form.email());
        if (email != null && !email.equals(existingUser.email()) && userRepository.existsByEmail(email)) {
            throw new DomainValidationException("Email tersebut sudah digunakan oleh akun lain.");
        }
        Student updatedStudent = new Student(userId, form.nim(), prodi, form.entryYear(), existingStudent.advisorUserId());
        if (!updatedStudent.nim().equals(existingStudent.nim()) && studentRepository.existsByNim(updatedStudent.nim())) {
            throw new DomainValidationException("NIM '" + updatedStudent.nim() + "' sudah terdaftar.");
        }

        transactionRunner.inTransaction(() -> {
            userRepository.update(existingUser.withProfile(form.displayName(), email, existingUser.phone(), existingUser.address()));
            studentRepository.update(updatedStudent);
            auditLogRepository.append(AuditLog.of(
                    "STUDENT_SAVE", actor.username(), actor.role().name(),
                    "Student", updatedStudent.nim(), "Memperbarui data mahasiswa " + updatedStudent.nim()
            ));
        });
    }

    public void deleteStudent(User actor, Long userId) {
        UserAdminUseCase.requireAdmin(actor.role());
        Student existing = studentRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Mahasiswa tidak ditemukan."));
        transactionRunner.inTransaction(() -> {
            userRepository.deleteById(userId);
            auditLogRepository.append(AuditLog.of(
                    "STUDENT_DELETE", actor.username(), actor.role().name(),
                    "Student", existing.nim(), "Menghapus mahasiswa " + existing.nim()
            ));
        });
    }

    // ================= Lecturers =================
    public List<LecturerRow> listLecturers(User actor, String query) {
        UserAdminUseCase.requireAdmin(actor.role());
        Map<Long, User> usersById = userRepository.findAllOrderByCreatedAtDesc().stream()
                .collect(Collectors.toMap(User::id, u -> u, (a, b) -> a));
        Map<Long, Long> courseCounts = courseRepository.findAllOrdered().stream()
                .collect(Collectors.groupingBy(Course::lecturerUserId, Collectors.counting()));
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return lecturerRepository.findAllOrderByNidn().stream()
                .map(l -> new LecturerRow(usersById.get(l.userId()), l, courseCounts.getOrDefault(l.userId(), 0L)))
                .filter(r -> r.user() != null)
                .filter(r -> needle.isEmpty()
                        || r.lecturer().nidn().toLowerCase(Locale.ROOT).contains(needle)
                        || r.user().displayName().toLowerCase(Locale.ROOT).contains(needle)
                        || r.lecturer().expertise().toLowerCase(Locale.ROOT).contains(needle))
                .toList();
    }

    public UserAdminUseCase.CreatedUser createLecturer(User actor, LecturerForm form) {
        UserAdminUseCase.requireAdmin(actor.role());
        Lecturer candidate = new Lecturer(null, form.nidn(), form.expertise());
        String username = User.normalizeUsername(candidate.nidn());
        String email = User.normalizeEmail(form.email());
        String displayName = User.normalizeDisplayName(form.displayName());

        if (userRepository.existsByUsername(username)) {
            throw new DuplicateUsernameException(username);
        }
        if (email != null && userRepository.existsByEmail(email)) {
            throw new DomainValidationException("Email tersebut sudah terdaftar pada akun lain.");
        }
        if (lecturerRepository.existsByNidn(candidate.nidn())) {
            throw new DomainValidationException("NIDN '" + candidate.nidn() + "' sudah terdaftar.");
        }

        String tempPassword = PasswordGenerator.generateTemporary();
        return transactionRunner.inTransaction(() -> {
            User savedUser = userRepository.save(new User(
                    null, username, email, displayName, passwordHasher.hash(tempPassword),
                    Role.DOSEN, true, true, null, null, null, Instant.now()
            ));
            lecturerRepository.save(new Lecturer(savedUser.id(), candidate.nidn(), candidate.expertise()));
            auditLogRepository.append(AuditLog.of(
                    "LECTURER_SAVE", actor.username(), actor.role().name(),
                    "Lecturer", candidate.nidn(), "Menambahkan dosen " + candidate.nidn()
            ));
            return new UserAdminUseCase.CreatedUser(savedUser, tempPassword);
        });
    }

    public void updateLecturer(User actor, Long userId, LecturerForm form) {
        UserAdminUseCase.requireAdmin(actor.role());
        User existingUser = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Dosen tidak ditemukan."));
        Lecturer existingLecturer = lecturerRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Data dosen tidak ditemukan."));

        String email = User.normalizeEmail(form.email());
        if (email != null && !email.equals(existingUser.email()) && userRepository.existsByEmail(email)) {
            throw new DomainValidationException("Email tersebut sudah digunakan oleh akun lain.");
        }
        Lecturer updatedLecturer = new Lecturer(userId, form.nidn(), form.expertise());
        if (!updatedLecturer.nidn().equals(existingLecturer.nidn()) && lecturerRepository.existsByNidn(updatedLecturer.nidn())) {
            throw new DomainValidationException("NIDN '" + updatedLecturer.nidn() + "' sudah terdaftar.");
        }

        transactionRunner.inTransaction(() -> {
            userRepository.update(existingUser.withProfile(form.displayName(), email, existingUser.phone(), existingUser.address()));
            lecturerRepository.update(updatedLecturer);
            auditLogRepository.append(AuditLog.of(
                    "LECTURER_SAVE", actor.username(), actor.role().name(),
                    "Lecturer", updatedLecturer.nidn(), "Memperbarui data dosen " + updatedLecturer.nidn()
            ));
        });
    }

    public void deleteLecturer(User actor, Long userId) {
        UserAdminUseCase.requireAdmin(actor.role());
        Lecturer existing = lecturerRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Dosen tidak ditemukan."));
        if (courseRepository.countByLecturer(userId) > 0) {
            throw new DomainValidationException("Dosen masih mengampu mata kuliah. Ganti dosen pengampu terlebih dahulu.");
        }
        transactionRunner.inTransaction(() -> {
            userRepository.deleteById(userId);
            auditLogRepository.append(AuditLog.of(
                    "LECTURER_DELETE", actor.username(), actor.role().name(),
                    "Lecturer", existing.nidn(), "Menghapus dosen " + existing.nidn()
            ));
        });
    }

    // ================= Courses =================
    public List<CourseRow> listCourses(User actor, String query) {
        UserAdminUseCase.requireAdmin(actor.role());
        Map<Long, User> usersById = userRepository.findAllOrderByCreatedAtDesc().stream()
                .collect(Collectors.toMap(User::id, u -> u, (a, b) -> a));
        Map<Long, Long> enrollmentCounts = enrollmentRepository.countByCourseIds();
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return courseRepository.findAllOrdered().stream()
                .map(c -> new CourseRow(
                        c,
                        usersById.containsKey(c.lecturerUserId()) ? usersById.get(c.lecturerUserId()).displayName() : "-",
                        enrollmentCounts.getOrDefault(c.id(), 0L)
                ))
                .filter(r -> needle.isEmpty()
                        || r.course().code().toLowerCase(Locale.ROOT).contains(needle)
                        || r.course().name().toLowerCase(Locale.ROOT).contains(needle)
                        || r.lecturerName().toLowerCase(Locale.ROOT).contains(needle))
                .toList();
    }

    public Course createCourse(User actor, CourseForm form) {
        UserAdminUseCase.requireAdmin(actor.role());
        ensureLecturerExists(form.lecturerUserId());
        Course candidate = new Course(null, form.code(), form.name(), form.credits(), form.semester(), form.lecturerUserId());
        if (courseRepository.existsByCode(candidate.code())) {
            throw new DomainValidationException("Kode mata kuliah '" + candidate.code() + "' sudah ada.");
        }
        Course saved = courseRepository.save(candidate);
        auditLogRepository.append(AuditLog.of(
                "COURSE_SAVE", actor.username(), actor.role().name(),
                "Course", saved.code(), "Menambahkan mata kuliah " + saved.code()
        ));
        return saved;
    }

    public Course updateCourse(User actor, Long courseId, CourseForm form) {
        UserAdminUseCase.requireAdmin(actor.role());
        Course existing = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Mata kuliah tidak ditemukan."));
        ensureLecturerExists(form.lecturerUserId());
        Course candidate = new Course(courseId, form.code(), form.name(), form.credits(), form.semester(), form.lecturerUserId());
        if (!candidate.code().equals(existing.code()) && courseRepository.existsByCode(candidate.code())) {
            throw new DomainValidationException("Kode mata kuliah '" + candidate.code() + "' sudah ada.");
        }
        Course updated = courseRepository.update(candidate);
        auditLogRepository.append(AuditLog.of(
                "COURSE_SAVE", actor.username(), actor.role().name(),
                "Course", updated.code(), "Memperbarui mata kuliah " + updated.code()
        ));
        return updated;
    }

    public void deleteCourse(User actor, Long courseId) {
        UserAdminUseCase.requireAdmin(actor.role());
        Course existing = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Mata kuliah tidak ditemukan."));
        transactionRunner.inTransaction(() -> {
            courseRepository.deleteById(courseId);
            auditLogRepository.append(AuditLog.of(
                    "COURSE_DELETE", actor.username(), actor.role().name(),
                    "Course", existing.code(), "Menghapus mata kuliah " + existing.code()
            ));
        });
    }

    // ================= Schedules =================
    public List<ScheduleRow> scheduleFor(User actor) {
        Map<Long, Course> coursesById = courseRepository.findAllOrdered().stream()
                .collect(Collectors.toMap(Course::id, c -> c));
        Map<Long, User> usersById = userRepository.findAllOrderByCreatedAtDesc().stream()
                .collect(Collectors.toMap(User::id, u -> u, (a, b) -> a));

        List<Schedule> schedules;
        if (actor.role() == Role.ADMIN) {
            schedules = scheduleRepository.findAllOrdered();
        } else if (actor.role() == Role.DOSEN) {
            Set<Long> taughtIds = courseRepository.findByLecturer(actor.id()).stream()
                    .map(Course::id).collect(Collectors.toSet());
            schedules = scheduleRepository.findByCourseIds(taughtIds);
        } else {
            Set<Long> takenIds = enrollmentRepository.findByStudent(actor.id()).stream()
                    .map(Enrollment::courseId).collect(Collectors.toSet());
            schedules = scheduleRepository.findByCourseIds(takenIds);
        }

        return schedules.stream()
                .map(s -> {
                    Course c = coursesById.get(s.courseId());
                    String lecturerName = (c != null && usersById.containsKey(c.lecturerUserId()))
                            ? usersById.get(c.lecturerUserId()).displayName() : "-";
                    return new ScheduleRow(s, c, lecturerName);
                })
                .filter(r -> r.course() != null)
                .toList();
    }

    public Schedule saveSchedule(
            User actor,
            Long scheduleIdOrNull,
            Long courseId,
            int dayOfWeek,
            LocalTime startTime,
            LocalTime endTime,
            String room
    ) {
        UserAdminUseCase.requireAdmin(actor.role());
        Course targetCourse = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Mata kuliah tidak ditemukan."));
        if (scheduleIdOrNull != null && scheduleRepository.findById(scheduleIdOrNull).isEmpty()) {
            throw new ResourceNotFoundException("Jadwal tidak ditemukan.");
        }
        Schedule candidate = new Schedule(scheduleIdOrNull, courseId, dayOfWeek, startTime, endTime, room);

        Map<Long, Course> coursesById = courseRepository.findAllOrdered().stream()
                .collect(Collectors.toMap(Course::id, c -> c));
        ScheduleConflictChecker.ensureNoConflict(candidate, targetCourse, scheduleRepository.findAllOrdered(), coursesById);

        Schedule saved = scheduleIdOrNull == null
                ? scheduleRepository.save(candidate)
                : scheduleRepository.update(candidate);
        auditLogRepository.append(AuditLog.of(
                "SCHEDULE_SAVE", actor.username(), actor.role().name(),
                "Schedule", String.valueOf(saved.id()),
                "Menyimpan jadwal " + targetCourse.code() + " ruang " + saved.room()
        ));
        return saved;
    }

    public void deleteSchedule(User actor, Long scheduleId) {
        UserAdminUseCase.requireAdmin(actor.role());
        Schedule existing = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Jadwal tidak ditemukan."));
        scheduleRepository.deleteById(scheduleId);
        auditLogRepository.append(AuditLog.of(
                "SCHEDULE_DELETE", actor.username(), actor.role().name(),
                "Schedule", String.valueOf(existing.id()),
                "Menghapus jadwal #" + existing.id()
        ));
    }

    // ================= Sample Data Seeding =================
    public void seedSampleDataIfEmpty(boolean demoEnabled) {
        if (!demoEnabled || !courseRepository.findAllOrdered().isEmpty()) {
            return;
        }
        User lecturer = userRepository.findByUsername("0401018801").orElse(null);
        if (lecturer == null) {
            return;
        }
        Long lecturerId = lecturer.id();

        transactionRunner.inTransaction(() -> {
            Map<String, Course> seededCourses = new LinkedHashMap<>();
            Object[][] mkDefs = {
                    {"IF101", "Algoritma dan Pemrograman", 3, 1},
                    {"IF102", "Matematika Diskrit", 3, 1},
                    {"IF201", "Pemrograman Berbasis Objek", 3, 2},
                    {"IF202", "Struktur Data", 3, 2},
                    {"IF301", "Basis Data", 3, 3},
                    {"IF302", "Jaringan Komputer", 3, 3},
                    {"IF303", "Sistem Operasi", 3, 3},
                    {"IF401", "Kecerdasan Buatan", 3, 4},
                    {"IF402", "Rekayasa Perangkat Lunak", 3, 4}
            };
            for (Object[] def : mkDefs) {
                Course saved = courseRepository.save(new Course(
                        null, (String) def[0], (String) def[1], (Integer) def[2], (Integer) def[3], lecturerId
                ));
                seededCourses.put(saved.code(), saved);
            }

            Object[][] schDefs = {
                    {"IF101", 1, 8, 0, 10, 30, "R.101"},
                    {"IF102", 1, 10, 30, 13, 0, "R.102"},
                    {"IF201", 2, 8, 0, 10, 30, "Lab-1"},
                    {"IF301", 2, 13, 0, 15, 30, "Lab-2"},
                    {"IF302", 3, 8, 0, 10, 0, "R.103"},
                    {"IF202", 3, 10, 0, 12, 30, "R.101"},
                    {"IF303", 4, 8, 0, 10, 30, "R.103"},
                    {"IF401", 4, 13, 0, 15, 30, "R.102"},
                    {"IF402", 5, 8, 0, 10, 30, "R.101"}
            };
            for (Object[] def : schDefs) {
                Course c = seededCourses.get((String) def[0]);
                scheduleRepository.save(new Schedule(
                        null,
                        c.id(),
                        (Integer) def[1],
                        LocalTime.of((Integer) def[2], (Integer) def[3]),
                        LocalTime.of((Integer) def[4], (Integer) def[5]),
                        (String) def[6]
                ));
            }

            User student = userRepository.findByUsername("ifs25001").orElse(null);
            if (student != null) {
                int[][] sampleScores = {{82, 78, 86}, {76, 80, 84}, {88, 85, 90}, {74, 72, 79}};
                List<String> gradedCodes = List.of("IF101", "IF102", "IF201", "IF202");
                for (int i = 0; i < gradedCodes.size(); i++) {
                    Course c = seededCourses.get(gradedCodes.get(i));
                    int[] s = sampleScores[i];
                    enrollmentRepository.save(Enrollment.taken(student.id(), c.id()).withScores(s[0], s[1], s[2], "system"));
                }
                for (String code : List.of("IF301", "IF302", "IF303")) {
                    Course c = seededCourses.get(code);
                    if ("IF301".equals(code)) {
                        enrollmentRepository.save(Enrollment.taken(student.id(), c.id()).withScores(88, 82, 90, "system"));
                    } else {
                        enrollmentRepository.save(Enrollment.taken(student.id(), c.id()));
                    }
                }
            }
        });
    }

    private void ensureLecturerExists(Long lecturerUserId) {
        if (lecturerUserId == null || lecturerRepository.findByUserId(lecturerUserId).isEmpty()) {
            throw new DomainValidationException("Dosen pengampu tidak ditemukan.");
        }
    }
}
