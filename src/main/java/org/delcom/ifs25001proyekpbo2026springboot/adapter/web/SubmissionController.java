package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ForbiddenActionException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ResourceNotFoundException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Assignment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SubmissionStatus;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AssignmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.CourseRepository;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.ClassroomUseCase;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/kelas/{courseId}/tugas/{assignmentId}")
public class SubmissionController {
    private static final String ATTR_TOAST_SUCCESS = "toastSuccess";
    private static final String ATTR_TOAST_ERROR = "toastError";
    private static final String REDIRECT_CLASS_PREFIX = "redirect:/kelas/";
    private static final String SEGMENT_ASSIGNMENTS = "tugas";

    private final ClassroomUseCase classroomUseCase;
    private final CourseRepository courseRepository;
    private final AssignmentRepository assignmentRepository;

    public SubmissionController(
            ClassroomUseCase classroomUseCase,
            CourseRepository courseRepository,
            AssignmentRepository assignmentRepository
    ) {
        this.classroomUseCase = classroomUseCase;
        this.courseRepository = courseRepository;
        this.assignmentRepository = assignmentRepository;
    }

    @PostMapping("/kumpul")
    public String submit(
            Authentication authentication,
            @PathVariable Long courseId,
            @PathVariable Long assignmentId,
            @RequestParam("file") MultipartFile file,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            var sub = classroomUseCase.submitAssignment(
                    principal.toDomainUser(),
                    assignmentId,
                    ClassroomController.toUploadedFile(file)
            );
            String msg = sub.status() == SubmissionStatus.SEDANG
                    ? "Tugas berhasil dikumpulkan dan sedang diperiksa oleh AI."
                    : "Tugas berhasil dikumpulkan.";
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, msg);
        } catch (DomainValidationException | ForbiddenActionException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return REDIRECT_CLASS_PREFIX + courseId + "?tab=tugas";
    }

    @GetMapping("/pengumpulan")
    public String listSubmissions(
            Authentication authentication,
            @PathVariable Long courseId,
            @PathVariable Long assignmentId,
            Model model
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Mata kuliah tidak ditemukan."));
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .filter(a -> a.courseId().equals(courseId))
                .orElseThrow(() -> new ResourceNotFoundException("Tugas tidak ditemukan."));
        List<ClassroomUseCase.SubmissionRow> rows = classroomUseCase.listSubmissions(principal.toDomainUser(), assignmentId);
        boolean hasPendingAi = rows.stream().anyMatch(r -> r.submission().status() == SubmissionStatus.SEDANG);

        model.addAttribute("course", course);
        model.addAttribute("assignment", assignment);
        model.addAttribute("rows", rows);
        model.addAttribute("hasPendingAi", hasPendingAi);
        model.addAttribute("aiAvailable", classroomUseCase.aiAvailable());
        return "classroom/submissions";
    }

    @GetMapping("/pengumpulan/{submissionId}")
    public String reviewDetail(
            Authentication authentication,
            @PathVariable Long courseId,
            @PathVariable Long assignmentId,
            @PathVariable Long submissionId,
            Model model
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        var review = classroomUseCase.submissionDetail(principal.toDomainUser(), assignmentId, submissionId);
        model.addAttribute("review", review);
        model.addAttribute("aiAvailable", classroomUseCase.aiAvailable());
        return "classroom/submission-review";
    }

    @PostMapping("/pengumpulan/{submissionId}/nilai-ai")
    public String gradeOneWithAi(
            Authentication authentication,
            @PathVariable Long courseId,
            @PathVariable Long assignmentId,
            @PathVariable Long submissionId,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            classroomUseCase.gradeWithAi(principal.toDomainUser(), submissionId);
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Penilaian AI dimulai untuk pengumpulan ini.");
        } catch (DomainValidationException | ForbiddenActionException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return assignmentPath(courseId, assignmentId) + "/pengumpulan/" + submissionId;
    }

    @PostMapping("/nilai-ai-semua")
    public String gradeAllWithAi(
            Authentication authentication,
            @PathVariable Long courseId,
            @PathVariable Long assignmentId,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            int count = classroomUseCase.gradeAllWithAi(principal.toDomainUser(), assignmentId);
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS,
                    count > 0 ? "Penilaian AI dimulai untuk " + count + " pengumpulan." : "Tidak ada pengumpulan yang perlu dinilai AI.");
        } catch (DomainValidationException | ForbiddenActionException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return assignmentPath(courseId, assignmentId) + "/pengumpulan";
    }

    private static String assignmentPath(Long courseId, Long assignmentId) {
        return REDIRECT_CLASS_PREFIX + courseId + '/' + SEGMENT_ASSIGNMENTS + '/' + assignmentId;
    }

    @PostMapping("/pengumpulan/{submissionId}/setujui")
    public String approveGrade(
            Authentication authentication,
            @PathVariable Long courseId,
            @PathVariable Long assignmentId,
            @PathVariable Long submissionId,
            @RequestParam String score,
            @RequestParam(defaultValue = "") String feedback,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            double numericScore = parseNumericScore(score);
            classroomUseCase.approveGrade(principal.toDomainUser(), submissionId, numericScore, feedback);
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Nilai tugas berhasil disetujui.");
        } catch (DomainValidationException | ForbiddenActionException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return assignmentPath(courseId, assignmentId) + "/pengumpulan/" + submissionId;
    }

    private static double parseNumericScore(String score) {
        try {
            return Double.parseDouble(score.trim().replace(',', '.'));
        } catch (NumberFormatException ex) {
            throw new DomainValidationException("Skor harus berupa angka 0 sampai 100.");
        }
    }
}
