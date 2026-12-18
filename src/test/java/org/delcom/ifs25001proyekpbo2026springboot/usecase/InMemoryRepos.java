package org.delcom.ifs25001proyekpbo2026springboot.usecase;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AiGradeResult;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Assignment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AuditLog;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Enrollment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Lecturer;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Material;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Schedule;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StoredFile;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Student;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StudySuggestion;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Submission;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SubmissionStatus;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AssignmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AuditLogRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.CourseRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.EnrollmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.FileStorage;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.LecturerRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.MaterialRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.PasswordHasher;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.RememberMeTokenCleaner;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.ScheduleRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudySuggestionRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.SubmissionRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.TransactionRunner;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.CourseAccessPolicy;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.stream.Collectors;

class InMemoryRepos {
    private final AtomicLong seq = new AtomicLong(1);
    final Path tempRoot;

    final Map<Long, User> userMap = new LinkedHashMap<>();
    final Map<Long, Student> studentMap = new LinkedHashMap<>();
    final Map<Long, Lecturer> lecturerMap = new LinkedHashMap<>();
    final Map<Long, Course> courseMap = new LinkedHashMap<>();
    final Map<Long, Schedule> scheduleMap = new LinkedHashMap<>();
    final List<Enrollment> enrollmentList = new ArrayList<>();
    final Map<Long, Material> materialMap = new LinkedHashMap<>();
    final Map<Long, Assignment> assignmentMap = new LinkedHashMap<>();
    final Map<Long, Submission> submissionMap = new LinkedHashMap<>();
    final Map<Long, StudySuggestion> suggestionMap = new LinkedHashMap<>();
    final List<AuditLog> auditList = new ArrayList<>();
    final List<String> cleanedRememberMeUsers = new ArrayList<>();

    InMemoryRepos() {
        try {
            this.tempRoot = Files.createDirectories(Path.of("target/test-uploads/unit-" + System.nanoTime()));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    final UserRepository users = new UserRepository() {
        @Override public Optional<User> findByUsername(String username) {
            return userMap.values().stream().filter(u -> u.username().equalsIgnoreCase(username)).findFirst();
        }
        @Override public Optional<User> findByUsernameOrEmail(String id) {
            return userMap.values().stream()
                    .filter(u -> u.username().equalsIgnoreCase(id) || (u.email() != null && u.email().equalsIgnoreCase(id)))
                    .findFirst();
        }
        @Override public Optional<User> findById(Long id) { return Optional.ofNullable(userMap.get(id)); }
        @Override public List<User> findAllOrderByCreatedAtDesc() {
            return userMap.values().stream()
                    .sorted(Comparator.comparing(User::createdAt).reversed().thenComparing(Comparator.comparing(User::id).reversed()))
                    .toList();
        }
        @Override public boolean existsByUsername(String username) { return findByUsername(username).isPresent(); }
        @Override public boolean existsByEmail(String email) {
            return email != null && userMap.values().stream().anyMatch(u -> email.equalsIgnoreCase(u.email()));
        }
        @Override public User save(User user) {
            long id = user.id() != null ? user.id() : seq.getAndIncrement();
            User saved = new User(id, user.username(), user.email(), user.displayName(), user.passwordHash(),
                    user.role(), user.active(), user.mustChangePassword(), user.phone(), user.address(),
                    user.photoKey(), user.createdAt() != null ? user.createdAt() : Instant.now());
            userMap.put(id, saved);
            return saved;
        }
        @Override public User update(User user) { userMap.put(user.id(), user); return user; }
        @Override public void updateActive(Long id, boolean active) {
            User u = userMap.get(id);
            if (u != null) {
                userMap.put(id, new User(u.id(), u.username(), u.email(), u.displayName(), u.passwordHash(),
                        u.role(), active, u.mustChangePassword(), u.phone(), u.address(), u.photoKey(), u.createdAt()));
            }
        }
        @Override public void updatePasswordHash(Long id, String hash, boolean mustChange) {
            User u = userMap.get(id);
            if (u != null) {
                userMap.put(id, new User(u.id(), u.username(), u.email(), u.displayName(), hash,
                        u.role(), u.active(), mustChange, u.phone(), u.address(), u.photoKey(), u.createdAt()));
            }
        }
        @Override public void deleteById(Long id) {
            userMap.remove(id);
            studentMap.remove(id);
            lecturerMap.remove(id);
            enrollmentList.removeIf(e -> Objects.equals(e.studentUserId(), id));
            submissionMap.values().removeIf(s -> Objects.equals(s.studentUserId(), id));
            suggestionMap.values().removeIf(s -> Objects.equals(s.studentUserId(), id));
        }
        @Override public long countActive() { return userMap.values().stream().filter(User::active).count(); }
    };

    final StudentRepository students = new StudentRepository() {
        @Override public Student save(Student s) { studentMap.put(s.userId(), s); return s; }
        @Override public Student update(Student s) { studentMap.put(s.userId(), s); return s; }
        @Override public Optional<Student> findByUserId(Long id) { return Optional.ofNullable(studentMap.get(id)); }
        @Override public Optional<Student> findByNim(String nim) {
            return studentMap.values().stream().filter(s -> s.nim().equalsIgnoreCase(nim)).findFirst();
        }
        @Override public boolean existsByNim(String nim) { return findByNim(nim).isPresent(); }
        @Override public List<Student> findAllOrderByNim() {
            return studentMap.values().stream().sorted(Comparator.comparing(Student::nim)).toList();
        }
        @Override public void setAdvisor(Long studentId, Long advisorId) {
            Student s = studentMap.get(studentId);
            if (s != null) {
                studentMap.put(studentId, new Student(s.userId(), s.nim(), s.studyProgram(), s.entryYear(), advisorId));
            }
        }
    };

    final LecturerRepository lecturers = new LecturerRepository() {
        @Override public Lecturer save(Lecturer l) { lecturerMap.put(l.userId(), l); return l; }
        @Override public Lecturer update(Lecturer l) { lecturerMap.put(l.userId(), l); return l; }
        @Override public Optional<Lecturer> findByUserId(Long id) { return Optional.ofNullable(lecturerMap.get(id)); }
        @Override public Optional<Lecturer> findByNidn(String nidn) {
            return lecturerMap.values().stream().filter(l -> l.nidn().equalsIgnoreCase(nidn)).findFirst();
        }
        @Override public List<Lecturer> findAllOrderByNidn() {
            return lecturerMap.values().stream().sorted(Comparator.comparing(Lecturer::nidn)).toList();
        }
        @Override public boolean existsByNidn(String nidn) { return findByNidn(nidn).isPresent(); }
    };

    final CourseRepository courses = new CourseRepository() {
        @Override public Course save(Course c) {
            long id = c.id() != null ? c.id() : seq.getAndIncrement();
            Course saved = new Course(id, c.code(), c.name(), c.credits(), c.semester(), c.lecturerUserId());
            courseMap.put(id, saved);
            return saved;
        }
        @Override public Course update(Course c) { courseMap.put(c.id(), c); return c; }
        @Override public Optional<Course> findById(Long id) { return Optional.ofNullable(courseMap.get(id)); }
        @Override public Optional<Course> findByCode(String code) {
            return courseMap.values().stream().filter(c -> c.code().equalsIgnoreCase(code)).findFirst();
        }
        @Override public List<Course> findAllOrdered() {
            return courseMap.values().stream()
                    .sorted(Comparator.comparingInt(Course::semester).thenComparing(Course::code))
                    .toList();
        }
        @Override public List<Course> findByLecturer(Long lecturerUserId) {
            return courseMap.values().stream().filter(c -> Objects.equals(c.lecturerUserId(), lecturerUserId)).toList();
        }
        @Override public boolean existsByCode(String code) { return findByCode(code).isPresent(); }
        @Override public long countByLecturer(Long lecturerUserId) {
            return courseMap.values().stream().filter(c -> Objects.equals(c.lecturerUserId(), lecturerUserId)).count();
        }
        @Override public void deleteById(Long id) {
            courseMap.remove(id);
            scheduleMap.values().removeIf(s -> Objects.equals(s.courseId(), id));
            enrollmentList.removeIf(e -> Objects.equals(e.courseId(), id));
        }
    };

    final ScheduleRepository schedules = new ScheduleRepository() {
        @Override public Schedule save(Schedule s) {
            long id = s.id() != null ? s.id() : seq.getAndIncrement();
            Schedule saved = new Schedule(id, s.courseId(), s.dayOfWeek(), s.startTime(), s.endTime(), s.room());
            scheduleMap.put(id, saved);
            return saved;
        }
        @Override public Schedule update(Schedule s) { scheduleMap.put(s.id(), s); return s; }
        @Override public Optional<Schedule> findById(Long id) { return Optional.ofNullable(scheduleMap.get(id)); }
        @Override public List<Schedule> findAllOrdered() {
            return scheduleMap.values().stream()
                    .sorted(Comparator.comparingInt(Schedule::dayOfWeek).thenComparing(Schedule::startTime))
                    .toList();
        }
        @Override public List<Schedule> findByCourseIds(Collection<Long> ids) {
            return findAllOrdered().stream().filter(s -> ids.contains(s.courseId())).toList();
        }
        @Override public void deleteById(Long id) { scheduleMap.remove(id); }
    };

    final EnrollmentRepository enrollments = new EnrollmentRepository() {
        @Override public Enrollment save(Enrollment e) {
            long id = e.id() != null ? e.id() : seq.getAndIncrement();
            Enrollment saved = new Enrollment(id, e.studentUserId(), e.courseId(), e.assignmentScore(),
                    e.midtermScore(), e.finalExamScore(), e.graded(), e.enrolledAt(), e.gradedAt(), e.gradedBy());
            enrollmentList.add(saved);
            return saved;
        }
        @Override public Enrollment update(Enrollment e) {
            enrollmentList.removeIf(x -> Objects.equals(x.studentUserId(), e.studentUserId()) && Objects.equals(x.courseId(), e.courseId()));
            enrollmentList.add(e);
            return e;
        }
        @Override public Optional<Enrollment> find(Long studentId, Long courseId) {
            return enrollmentList.stream()
                    .filter(e -> Objects.equals(e.studentUserId(), studentId) && Objects.equals(e.courseId(), courseId))
                    .findFirst();
        }
        @Override public List<Enrollment> findByStudent(Long studentId) {
            return enrollmentList.stream().filter(e -> Objects.equals(e.studentUserId(), studentId)).toList();
        }
        @Override public List<Enrollment> findByCourse(Long courseId) {
            return enrollmentList.stream().filter(e -> Objects.equals(e.courseId(), courseId)).toList();
        }
        @Override public List<Enrollment> findAll() { return List.copyOf(enrollmentList); }
        @Override public Map<Long, Long> countByCourseIds() {
            return enrollmentList.stream().collect(Collectors.groupingBy(Enrollment::courseId, Collectors.counting()));
        }
        @Override public void delete(Long studentId, Long courseId) {
            enrollmentList.removeIf(e -> Objects.equals(e.studentUserId(), studentId) && Objects.equals(e.courseId(), courseId));
        }
    };

    final MaterialRepository materials = new MaterialRepository() {
        @Override public Material save(Material m) {
            long id = m.id() != null ? m.id() : seq.getAndIncrement();
            Material saved = new Material(id, m.courseId(), m.title(), m.content(), m.authorUsername(),
                    m.fileOriginalName(), m.fileKey(), m.createdAt() != null ? m.createdAt() : Instant.now());
            materialMap.put(id, saved);
            return saved;
        }
        @Override public Optional<Material> findById(Long id) { return Optional.ofNullable(materialMap.get(id)); }
        @Override public List<Material> findByCourseNewestFirst(Long courseId) {
            return materialMap.values().stream()
                    .filter(m -> Objects.equals(m.courseId(), courseId))
                    .sorted(Comparator.comparing(Material::createdAt).reversed().thenComparing(Comparator.comparing(Material::id).reversed()))
                    .toList();
        }
        @Override public List<Material> findByCourseIdsNewestFirst(List<Long> courseIds) {
            return materialMap.values().stream()
                    .filter(m -> courseIds.contains(m.courseId()))
                    .sorted(Comparator.comparing(Material::createdAt).reversed())
                    .toList();
        }
    };

    final AssignmentRepository assignments = new AssignmentRepository() {
        @Override public Assignment save(Assignment a) {
            long id = a.id() != null ? a.id() : seq.getAndIncrement();
            Assignment saved = new Assignment(id, a.courseId(), a.title(), a.description(), a.dueDate(),
                    a.rubric(), a.fileOriginalName(), a.fileKey(), a.createdAt() != null ? a.createdAt() : Instant.now());
            assignmentMap.put(id, saved);
            return saved;
        }
        @Override public Optional<Assignment> findById(Long id) { return Optional.ofNullable(assignmentMap.get(id)); }
        @Override public List<Assignment> findByCourseOrderByDue(Long courseId) {
            return assignmentMap.values().stream()
                    .filter(a -> Objects.equals(a.courseId(), courseId))
                    .sorted(Comparator.comparing(Assignment::dueDate))
                    .toList();
        }
        @Override public List<Assignment> findByCourseIdsOrderByDue(List<Long> courseIds) {
            return assignmentMap.values().stream()
                    .filter(a -> courseIds.contains(a.courseId()))
                    .sorted(Comparator.comparing(Assignment::dueDate))
                    .toList();
        }
    };

    final SubmissionRepository submissions = new SubmissionRepository() {
        @Override public Optional<Submission> findByAssignmentAndStudent(Long assignmentId, Long studentId) {
            return submissionMap.values().stream()
                    .filter(s -> Objects.equals(s.assignmentId(), assignmentId) && Objects.equals(s.studentUserId(), studentId))
                    .findFirst();
        }
        @Override public Optional<Submission> findById(Long id) { return Optional.ofNullable(submissionMap.get(id)); }
        @Override public List<Submission> findByAssignment(Long assignmentId) {
            return submissionMap.values().stream().filter(s -> Objects.equals(s.assignmentId(), assignmentId)).toList();
        }
        @Override public List<Submission> findByStudentAndCourse(Long studentId, Long courseId) {
            return submissionMap.values().stream()
                    .filter(s -> Objects.equals(s.studentUserId(), studentId))
                    .filter(s -> assignmentMap.get(s.assignmentId()) != null
                            && Objects.equals(assignmentMap.get(s.assignmentId()).courseId(), courseId))
                    .toList();
        }
        @Override public List<Submission> findRecentForLecturer(Long lecturerUserId, int limit) {
            return submissionMap.values().stream()
                    .filter(s -> {
                        Assignment a = assignmentMap.get(s.assignmentId());
                        Course c = a != null ? courseMap.get(a.courseId()) : null;
                        return c != null && Objects.equals(c.lecturerUserId(), lecturerUserId);
                    })
                    .sorted(Comparator.comparing(Submission::submittedAt).reversed())
                    .limit(limit)
                    .toList();
        }
        @Override public Submission upsertNewAttempt(Long assignmentId, Long studentId, StoredFile file, SubmissionStatus initial) {
            Optional<Submission> existing = findByAssignmentAndStudent(assignmentId, studentId);
            long id = existing.map(Submission::id).orElseGet(seq::getAndIncrement);
            int attempt = existing.map(s -> s.attempt() + 1).orElse(1);
            Submission next = new Submission(id, assignmentId, studentId, file.originalName(), file.storageKey(),
                    Instant.now(), attempt, initial, null, null, null, null, null, null, null, null, null, null);
            submissionMap.put(id, next);
            return next;
        }
        @Override public boolean markAiResult(Long id, int attempt, AiGradeResult r) {
            Submission s = submissionMap.get(id);
            if (s == null || s.attempt() != attempt || s.status() != SubmissionStatus.SEDANG) {
                return false;
            }
            submissionMap.put(id, new Submission(s.id(), s.assignmentId(), s.studentUserId(), s.fileOriginalName(), s.fileKey(),
                    s.submittedAt(), s.attempt(), SubmissionStatus.DRAFT_AI, r.score(), r.confidence(), r.breakdown(), r.feedback(),
                    Instant.now(), null, null, null, null, null));
            return true;
        }
        @Override public boolean markAiFailed(Long id, int attempt, String note) {
            Submission s = submissionMap.get(id);
            if (s == null || s.attempt() != attempt || s.status() != SubmissionStatus.SEDANG) {
                return false;
            }
            submissionMap.put(id, new Submission(s.id(), s.assignmentId(), s.studentUserId(), s.fileOriginalName(), s.fileKey(),
                    s.submittedAt(), s.attempt(), SubmissionStatus.GAGAL, null, null, null, null, Instant.now(), note,
                    null, null, null, null));
            return true;
        }
        @Override public void markGrading(Long id) {
            Submission s = submissionMap.get(id);
            if (s != null) {
                submissionMap.put(id, new Submission(s.id(), s.assignmentId(), s.studentUserId(), s.fileOriginalName(), s.fileKey(),
                        s.submittedAt(), s.attempt(), SubmissionStatus.SEDANG, null, null, null, null, null, null,
                        null, null, null, null));
            }
        }
        @Override public void approve(Long id, double score, String feedback, String approvedBy) {
            Submission s = submissionMap.get(id);
            if (s != null) {
                submissionMap.put(id, new Submission(s.id(), s.assignmentId(), s.studentUserId(), s.fileOriginalName(), s.fileKey(),
                        s.submittedAt(), s.attempt(), SubmissionStatus.FINAL, s.aiScore(), s.aiConfidence(), s.aiBreakdown(), s.aiFeedback(),
                        s.aiGradedAt(), s.failureNote(), score, feedback, Instant.now(), approvedBy));
            }
        }
        @Override public long countByStatusForLecturer(SubmissionStatus status, Long lecturerUserId) {
            return submissionMap.values().stream()
                    .filter(s -> s.status() == status)
                    .filter(s -> {
                        Assignment a = assignmentMap.get(s.assignmentId());
                        Course c = a != null ? courseMap.get(a.courseId()) : null;
                        return c != null && Objects.equals(c.lecturerUserId(), lecturerUserId);
                    })
                    .count();
        }
        @Override public long countByStatusAll(SubmissionStatus status) {
            return submissionMap.values().stream().filter(s -> s.status() == status).count();
        }
    };

    final StudySuggestionRepository suggestions = new StudySuggestionRepository() {
        @Override public StudySuggestion save(StudySuggestion s) {
            long id = s.id() != null ? s.id() : seq.getAndIncrement();
            StudySuggestion saved = new StudySuggestion(id, s.studentUserId(), s.courseId(), s.title(), s.kind(),
                    s.topic(), s.keywords(), s.reason(), s.exercise(), s.answerKey(),
                    s.createdAt() != null ? s.createdAt() : Instant.now());
            suggestionMap.put(id, saved);
            return saved;
        }
        @Override public List<StudySuggestion> findByStudentAndCourse(Long studentId, Long courseId) {
            return suggestionMap.values().stream()
                    .filter(s -> Objects.equals(s.studentUserId(), studentId) && Objects.equals(s.courseId(), courseId))
                    .toList();
        }
        @Override public Optional<StudySuggestion> findById(Long id) { return Optional.ofNullable(suggestionMap.get(id)); }
        @Override public void deleteById(Long id) { suggestionMap.remove(id); }
    };

    final AuditLogRepository audit = new AuditLogRepository() {
        @Override public AuditLog append(AuditLog entry) {
            long id = entry.id() != null ? entry.id() : seq.getAndIncrement();
            AuditLog saved = new AuditLog(id, entry.action(), entry.actorUsername(), entry.actorRole(),
                    entry.entityType(), entry.entityId(), entry.detail(),
                    entry.createdAt() != null ? entry.createdAt() : Instant.now());
            auditList.add(saved);
            return saved;
        }
        @Override public List<AuditLog> findRecent(int limit) {
            return auditList.stream().sorted(Comparator.comparing(AuditLog::id).reversed()).limit(limit).toList();
        }
        @Override public List<AuditLog> findRecentByActor(String username, int limit) {
            return auditList.stream().filter(a -> a.actorUsername().equalsIgnoreCase(username))
                    .sorted(Comparator.comparing(AuditLog::id).reversed()).limit(limit).toList();
        }
        @Override public List<AuditLog> search(String action, String actor, Instant from, Instant to, int limit, int offset) {
            return filterAudit(action, actor, from, to).stream()
                    .sorted(Comparator.comparing(AuditLog::id).reversed())
                    .skip(offset).limit(limit).toList();
        }
        @Override public long count(String action, String actor, Instant from, Instant to) {
            return filterAudit(action, actor, from, to).size();
        }
        private List<AuditLog> filterAudit(String action, String actor, Instant from, Instant to) {
            return auditList.stream()
                    .filter(a -> action == null || action.isBlank() || a.action().equalsIgnoreCase(action))
                    .filter(a -> actor == null || actor.isBlank() || a.actorUsername().equalsIgnoreCase(actor))
                    .filter(a -> from == null || !a.createdAt().isBefore(from))
                    .filter(a -> to == null || !a.createdAt().isAfter(to))
                    .toList();
        }
    };

    final PasswordHasher hasher = new PasswordHasher() {
        @Override public String hash(String raw) { return "HASH:" + raw; }
        @Override public boolean matches(String raw, String hashed) { return raw != null && ("HASH:" + raw).equals(hashed); }
    };

    final RememberMeTokenCleaner tokenCleaner = cleanedRememberMeUsers::add;

    final TransactionRunner tx = new TransactionRunner() {
        @Override public <T> T inTransaction(Supplier<T> work) { return work.get(); }
    };

    final FileStorage storage = new FileStorage() {
        @Override public StoredFile saveAttachment(String category, String originalName, InputStream in, long size) {
            return store(category, originalName, in);
        }
        @Override public StoredFile saveSubmission(Long assignmentId, Long studentUserId, String originalName, InputStream in, long size) {
            return store("sub-" + assignmentId + "-" + studentUserId, originalName, in);
        }
        @Override public String savePhoto(Long userId, InputStream image) {
            return store("photos", "photo-" + userId + ".png", image).storageKey();
        }
        @Override public Path resolve(String storageKey) { return tempRoot.resolve(storageKey); }
        @Override public void delete(String storageKey) {
            try {
                Files.deleteIfExists(tempRoot.resolve(storageKey));
            } catch (IOException ignored) {
                // Best-effort cleanup in test storage
            }
        }
        private StoredFile store(String dir, String name, InputStream in) {
            try {
                Files.createDirectories(tempRoot.resolve(dir));
                String key = dir + "/" + seq.getAndIncrement() + "_" + name;
                Files.copy(in, tempRoot.resolve(key), StandardCopyOption.REPLACE_EXISTING);
                return new StoredFile(name, key);
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        }
    };

    CourseAccessPolicy accessPolicy() {
        return new CourseAccessPolicy(courses, enrollments);
    }
}
