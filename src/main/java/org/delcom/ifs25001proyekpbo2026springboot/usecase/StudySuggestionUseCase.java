package org.delcom.ifs25001proyekpbo2026springboot.usecase;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ForbiddenActionException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ResourceNotFoundException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Assignment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AuditLog;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Enrollment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.LearningContext;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Material;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StudySuggestion;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SuggestionKind;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SuggestionProposal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AssignmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AuditLogRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.EnrollmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.MaterialRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudySuggestionAi;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudySuggestionRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.CourseAccessPolicy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public class StudySuggestionUseCase {
    public record SuggestionStores(
            MaterialRepository materials,
            AssignmentRepository assignments,
            EnrollmentRepository enrollments,
            StudySuggestionRepository suggestions
    ) {
    }

    public record SuggestionServices(
            CourseAccessPolicy accessPolicy,
            StudySuggestionAi ai,
            AuditLogRepository audit,
            Executor aiExecutor
    ) {
    }

    public static final int DEFAULT_COUNT = 6;
    public static final int EXERCISE_COUNT = 3;
    private static final int MAX_FOCUS_CONTENT = 6000;
    private static final int MAX_MATERIALS = 8;
    private static final int MAX_ASSIGNMENTS = 8;
    private static final int SNIPPET_LEN = 200;

    private final CourseAccessPolicy accessPolicy;
    private final MaterialRepository materialRepository;
    private final AssignmentRepository assignmentRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final StudySuggestionRepository suggestionRepository;
    private final StudySuggestionAi studySuggestionAi;
    private final AuditLogRepository auditLogRepository;
    private final Executor aiExecutor;

    public StudySuggestionUseCase(SuggestionStores stores, SuggestionServices services) {
        this.accessPolicy = Objects.requireNonNull(services.accessPolicy());
        this.materialRepository = Objects.requireNonNull(stores.materials());
        this.assignmentRepository = Objects.requireNonNull(stores.assignments());
        this.enrollmentRepository = Objects.requireNonNull(stores.enrollments());
        this.suggestionRepository = Objects.requireNonNull(stores.suggestions());
        this.studySuggestionAi = Objects.requireNonNull(services.ai());
        this.auditLogRepository = Objects.requireNonNull(services.audit());
        this.aiExecutor = Objects.requireNonNull(services.aiExecutor());
    }

    public boolean aiAvailable() {
        return studySuggestionAi.tersedia();
    }

    public String aiConfigMessage() {
        return studySuggestionAi.pesanKonfigurasi();
    }

    public List<Course> availableCourses(User student) {
        requireStudent(student);
        return accessPolicy.coursesFor(student);
    }

    public List<Material> materialsForCourse(User student, Long courseId) {
        requireStudent(student);
        accessPolicy.check(student, courseId);
        return materialRepository.findByCourseNewestFirst(courseId);
    }

    public CompletableFuture<List<SuggestionProposal>> suggestAsync(
            User student,
            Long courseId,
            Long materialId,
            SuggestionKind onlyKind
    ) {
        requireStudent(student);
        Course course = accessPolicy.check(student, courseId);
        if (!studySuggestionAi.tersedia()) {
            throw new DomainValidationException(studySuggestionAi.pesanKonfigurasi());
        }
        LearningContext context = buildContext(student, course, materialId, onlyKind);
        return CompletableFuture.supplyAsync(() -> clean(studySuggestionAi.sarankan(context), context), aiExecutor);
    }

    public int save(User student, Long courseId, List<SuggestionProposal> chosen) {
        requireStudent(student);
        Course course = accessPolicy.check(student, courseId);
        if (chosen == null || chosen.isEmpty()) {
            throw new DomainValidationException("Pilih minimal satu saran untuk disimpan.");
        }
        Set<String> existingTitles = suggestionRepository.findByStudentAndCourse(student.id(), courseId).stream()
                .map(s -> s.title().trim().toLowerCase(Locale.ROOT))
                .collect(HashSet::new, HashSet::add, HashSet::addAll);

        int count = 0;
        for (SuggestionProposal p : chosen) {
            if (isValidProposal(p) && existingTitles.add(p.title().trim().toLowerCase(Locale.ROOT))) {
                suggestionRepository.save(StudySuggestion.fromProposal(student.id(), courseId, p));
                count++;
            }
        }
        if (count > 0) {
            auditLogRepository.append(AuditLog.of(
                    "SUGGESTION_SAVE", student.username(), student.role().name(),
                    "StudySuggestion", course.code(),
                    "Menyimpan " + count + " saran belajar untuk " + course.code()
            ));
        }
        return count;
    }

    public List<StudySuggestion> list(User student, Long courseId) {
        requireStudent(student);
        accessPolicy.check(student, courseId);
        return suggestionRepository.findByStudentAndCourse(student.id(), courseId);
    }

    public void delete(User student, Long suggestionId) {
        requireStudent(student);
        StudySuggestion existing = suggestionRepository.findById(suggestionId)
                .orElseThrow(() -> new ResourceNotFoundException("Saran belajar tidak ditemukan."));
        if (!Objects.equals(existing.studentUserId(), student.id())) {
            throw new ForbiddenActionException("Anda tidak berhak menghapus saran belajar ini.");
        }
        suggestionRepository.deleteById(suggestionId);
        auditLogRepository.append(AuditLog.of(
                "SUGGESTION_DELETE", student.username(), student.role().name(),
                "StudySuggestion", String.valueOf(suggestionId),
                "Menghapus saran belajar #" + suggestionId
        ));
    }

    LearningContext buildContext(User student, Course course, Long materialId, SuggestionKind onlyKind) {
        Material focus = null;
        if (materialId != null) {
            focus = materialRepository.findById(materialId)
                    .filter(m -> Objects.equals(m.courseId(), course.id()))
                    .orElseThrow(() -> new ResourceNotFoundException("Materi tidak ditemukan pada mata kuliah ini."));
        }

        List<String> materialSummaries = materialRepository.findByCourseNewestFirst(course.id()).stream()
                .limit(MAX_MATERIALS)
                .map(m -> m.title() + (m.content().isBlank() ? "" : ": " + snippet(m.content())))
                .toList();
        List<String> assignmentTitles = assignmentRepository.findByCourseOrderByDue(course.id()).stream()
                .sorted(Comparator.comparing(Assignment::dueDate).reversed())
                .limit(MAX_ASSIGNMENTS)
                .map(Assignment::title)
                .toList();

        Double finalScore = enrollmentRepository.find(student.id(), course.id())
                .filter(Enrollment::graded)
                .map(Enrollment::finalScore)
                .orElse(null);
        List<String> alreadySaved = suggestionRepository.findByStudentAndCourse(student.id(), course.id()).stream()
                .map(StudySuggestion::title)
                .toList();

        int requestedCount = onlyKind == SuggestionKind.LATIHAN ? EXERCISE_COUNT : DEFAULT_COUNT;
        if (focus == null) {
            return new LearningContext(
                    course.code(), course.name(), course.semester(),
                    materialSummaries, assignmentTitles, finalScore, alreadySaved,
                    requestedCount, null, null, null, null, onlyKind
            );
        }

        String focusText = focus.content().replaceAll("[ \\t]+", " ").trim();
        if (focusText.length() > MAX_FOCUS_CONTENT) {
            focusText = focusText.substring(0, MAX_FOCUS_CONTENT) + "\u2026";
        }
        return new LearningContext(
                course.code(), course.name(), course.semester(),
                materialSummaries, assignmentTitles, finalScore, alreadySaved,
                requestedCount, focus.title(), focusText,
                focus.fileOriginalName(), focus.fileKey(), onlyKind
        );
    }

    static List<SuggestionProposal> clean(List<SuggestionProposal> raw, LearningContext ctx) {
        Set<String> seen = new HashSet<>();
        for (String title : ctx.alreadySavedTitles()) {
            seen.add(title.trim().toLowerCase(Locale.ROOT));
        }
        List<SuggestionProposal> cleaned = new ArrayList<>();
        if (raw != null) {
            for (SuggestionProposal p : raw) {
                if (isAcceptedProposal(p, ctx, seen)) {
                    cleaned.add(p);
                }
                if (cleaned.size() == ctx.requestedCount()) {
                    break;
                }
            }
        }
        if (cleaned.isEmpty()) {
            throw new DomainValidationException("AI tidak memberikan saran baru. Coba lagi nanti.");
        }
        return cleaned;
    }

    private static boolean isAcceptedProposal(SuggestionProposal p, LearningContext ctx, Set<String> seen) {
        if (!isValidProposal(p)) {
            return false;
        }
        if (ctx.onlyKind() != null && p.kind() != ctx.onlyKind()) {
            return false;
        }
        return seen.add(p.title().trim().toLowerCase(Locale.ROOT));
    }

    private static boolean isValidProposal(SuggestionProposal p) {
        return p != null && p.title() != null && !p.title().isBlank() && p.kind() != null;
    }

    private static String snippet(String text) {
        String compact = text.replaceAll("\\s+", " ").trim();
        return compact.length() <= SNIPPET_LEN ? compact : compact.substring(0, SNIPPET_LEN) + "\u2026";
    }

    private static void requireStudent(User actor) {
        if (actor == null || actor.role() != Role.MAHASISWA) {
            throw new ForbiddenActionException("Saran belajar hanya tersedia untuk mahasiswa.");
        }
    }
}
