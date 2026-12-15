package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ForbiddenActionException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Student;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.GradingUseCase;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.List;

@Controller
public class GradingController {
    private static final String ATTR_TOAST_SUCCESS = "toastSuccess";
    private static final String ATTR_TOAST_ERROR = "toastError";

    public record IpBarView(String label, String valueText, int x, int y, int width, int height) {
    }

    private final GradingUseCase gradingUseCase;
    private final StudentRepository studentRepository;

    public GradingController(GradingUseCase gradingUseCase, StudentRepository studentRepository) {
        this.gradingUseCase = gradingUseCase;
        this.studentRepository = studentRepository;
    }

    @GetMapping("/nilai")
    public String gradingPage(
            Authentication authentication,
            @RequestParam(required = false) Long matkul,
            Model model
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        var actor = principal.toDomainUser();
        List<Course> courses = gradingUseCase.gradableCourses(actor);
        model.addAttribute("courses", courses);

        Long selectedCourseId = matkul;
        if (selectedCourseId == null && !courses.isEmpty()) {
            selectedCourseId = courses.get(0).id();
        }
        model.addAttribute("selectedCourseId", selectedCourseId);
        if (selectedCourseId != null) {
            model.addAttribute("roster", gradingUseCase.rosterFor(actor, selectedCourseId));
        }
        model.addAttribute("isAdmin", principal.role() == Role.ADMIN);
        return "grading/input";
    }

    @PostMapping("/nilai/{courseId}/{studentId}")
    public String saveGrade(
            Authentication authentication,
            @PathVariable Long courseId,
            @PathVariable Long studentId,
            @RequestParam String assignmentScore,
            @RequestParam String midtermScore,
            @RequestParam String finalExamScore,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            double a = parseScore(assignmentScore, "Tugas");
            double m = parseScore(midtermScore, "UTS");
            double f = parseScore(finalExamScore, "UAS");
            gradingUseCase.saveGrade(principal.toDomainUser(), courseId, studentId, a, m, f);
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Nilai mahasiswa berhasil disimpan.");
        } catch (DomainValidationException | ForbiddenActionException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return "redirect:/nilai?matkul=" + courseId;
    }

    @PostMapping("/nilai/{courseId}/{studentId}/hapus")
    public String deleteGrade(
            Authentication authentication,
            @PathVariable Long courseId,
            @PathVariable Long studentId,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            gradingUseCase.deleteGrade(principal.toDomainUser(), courseId, studentId);
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Nilai mahasiswa berhasil dihapus.");
        } catch (DomainValidationException | ForbiddenActionException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return "redirect:/nilai?matkul=" + courseId;
    }

    @GetMapping("/transkrip")
    public String transcriptPage(
            Authentication authentication,
            @RequestParam(required = false) String nim,
            Model model
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        var actor = principal.toDomainUser();
        List<GradingUseCase.StudentOption> options = gradingUseCase.accessibleStudentsForTranscript(actor);
        model.addAttribute("studentOptions", options);

        Long targetStudentId = resolveTargetStudentId(principal, nim, options);
        model.addAttribute("selectedNim", nim);
        model.addAttribute("canExport", principal.role() != Role.DOSEN && targetStudentId != null);

        if (targetStudentId != null) {
            GradingUseCase.Transcript transcript = gradingUseCase.transcript(actor, targetStudentId);
            model.addAttribute("transcript", transcript);
            model.addAttribute("selectedNim", transcript.student().nim());
            model.addAttribute("ipBars", buildIpBars(transcript));
        }
        return "grading/transcript";
    }

    @GetMapping("/transkrip/export.csv")
    public ResponseEntity<byte[]> exportCsv(
            Authentication authentication,
            @RequestParam(required = false) String nim
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        var actor = principal.toDomainUser();
        List<GradingUseCase.StudentOption> options = gradingUseCase.accessibleStudentsForTranscript(actor);
        Long targetStudentId = resolveTargetStudentId(principal, nim, options);
        byte[] csv = gradingUseCase.exportCsv(actor, targetStudentId);
        String filename = "transkrip" + (nim != null && !nim.isBlank() ? "-" + nim.trim() : "") + ".csv";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv);
    }

    private Long resolveTargetStudentId(
            SatiPrincipal principal,
            String nim,
            List<GradingUseCase.StudentOption> options
    ) {
        if (principal.role() == Role.MAHASISWA) {
            return principal.id();
        }
        if (nim != null && !nim.isBlank()) {
            return studentRepository.findByNim(Student.normalizeNim(nim))
                    .map(Student::userId)
                    .orElse(null);
        }
        return options.isEmpty() ? null : options.get(0).userId();
    }

    private double parseScore(String raw, String label) {
        try {
            return Double.parseDouble(raw == null ? "" : raw.trim().replace(',', '.'));
        } catch (NumberFormatException ex) {
            throw new DomainValidationException("Nilai " + label + " harus berupa angka.");
        }
    }

    public static List<IpBarView> buildIpBars(GradingUseCase.Transcript transcript) {
        var entries = new ArrayList<>(transcript.ipPerSemester().entrySet());
        List<IpBarView> bars = new ArrayList<>();
        if (entries.isEmpty()) {
            return bars;
        }
        int chartWidth = 420;
        int baseBottom = 140;
        int maxBarHeight = 104;
        int slotWidth = Math.max(48, (chartWidth - 40) / entries.size());
        int barWidth = Math.min(36, slotWidth - 14);
        for (int i = 0; i < entries.size(); i++) {
            var e = entries.get(i);
            double ip = Math.max(0.0, Math.min(4.0, e.getValue()));
            int h = (int) Math.round((ip / 4.0) * maxBarHeight);
            int x = 32 + i * slotWidth + (slotWidth - barWidth) / 2;
            int y = baseBottom - h;
            bars.add(new IpBarView("Sem " + e.getKey(), Formatters.decimal2(ip), x, y, barWidth, Math.max(4, h)));
        }
        return bars;
    }
}
