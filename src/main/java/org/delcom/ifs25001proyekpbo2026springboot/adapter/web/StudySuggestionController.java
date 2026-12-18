package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import jakarta.servlet.http.HttpSession;
import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ForbiddenActionException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Material;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StudySuggestion;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SuggestionKind;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SuggestionProposal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.SearchLinkBuilder;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.StudySuggestionUseCase;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

@Controller
@RequestMapping("/saran-belajar")
public class StudySuggestionController {
    private static final String SESSION_JOB_ATTR = "SATI_SUGGESTION_JOB";
    private static final String SESSION_PREVIEW_ATTR = "SATI_SUGGESTION_PREVIEW";
    private static final String ATTR_TOAST_SUCCESS = "toastSuccess";
    private static final String ATTR_TOAST_ERROR = "toastError";

    public record SavedSuggestionView(StudySuggestion item, String searchUrl) {
    }

    public record PreviewProposalView(int index, SuggestionProposal proposal, String searchUrl) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    // shortcut: preview & future saran belajar disimpan di sesi pengguna (tidak dibagi antar-instance)
    private static final class SuggestionSessionJob implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
        private final String token;
        private final Long courseId;
        private transient List<SuggestionProposal> result;
        private String errorMessage;
        private transient boolean completed;

        SuggestionSessionJob(String token, Long courseId, CompletableFuture<List<SuggestionProposal>> future) {
            this.token = token;
            this.courseId = courseId;
            future.whenComplete((list, err) -> {
                if (err != null) {
                    Throwable cause = err instanceof CompletionException && err.getCause() != null ? err.getCause() : err;
                    this.errorMessage = cause.getMessage();
                } else {
                    this.result = list;
                }
                this.completed = true;
            });
        }

        boolean isDone() {
            return completed || result != null || errorMessage != null;
        }

        String token() {
            return token;
        }

        Long courseId() {
            return courseId;
        }

        List<SuggestionProposal> result() {
            return result;
        }

        String errorMessage() {
            return errorMessage;
        }
    }

    private final StudySuggestionUseCase studySuggestionUseCase;

    public StudySuggestionController(StudySuggestionUseCase studySuggestionUseCase) {
        this.studySuggestionUseCase = studySuggestionUseCase;
    }

    @GetMapping
    public String index(
            Authentication authentication,
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) Long materialId,
            HttpSession session,
            Model model
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        var actor = principal.toDomainUser();
        List<Course> courses = studySuggestionUseCase.availableCourses(actor);
        model.addAttribute("courses", courses);
        model.addAttribute("aiAvailable", studySuggestionUseCase.aiAvailable());
        model.addAttribute("aiConfigMessage", studySuggestionUseCase.aiConfigMessage());

        Long selectedCourseId = resolveCourseId(courseId, courses);
        model.addAttribute("selectedCourseId", selectedCourseId);
        model.addAttribute("selectedMaterialId", materialId);

        if (selectedCourseId != null) {
            populateCourseData(actor, selectedCourseId, materialId, model);
        }
        applyPendingJobState(session, model);
        populatePreviewList(session, model);
        return "suggestions/index";
    }

    private static Long resolveCourseId(Long requestedId, List<Course> courses) {
        if (requestedId != null) {
            return requestedId;
        }
        return courses.isEmpty() ? null : courses.get(0).id();
    }

    private void populateCourseData(
            org.delcom.ifs25001proyekpbo2026springboot.domain.model.User actor,
            Long selectedCourseId,
            Long requestedMaterialId,
            Model model
    ) {
        List<Material> materials = studySuggestionUseCase.materialsForCourse(actor, selectedCourseId);
        model.addAttribute("materials", materials);
        if (requestedMaterialId == null && !materials.isEmpty()) {
            model.addAttribute("selectedMaterialId", materials.get(0).id());
        }
        List<SavedSuggestionView> saved = studySuggestionUseCase.list(actor, selectedCourseId).stream()
                .map(s -> new SavedSuggestionView(s, SearchLinkBuilder.buildUrl(s.kind(), s.keywords(), s.title())))
                .toList();
        model.addAttribute("savedList", saved);
    }

    private static void applyPendingJobState(HttpSession session, Model model) {
        Object jobObj = session.getAttribute(SESSION_JOB_ATTR);
        if (!(jobObj instanceof SuggestionSessionJob job)) {
            return;
        }
        if (!job.isDone()) {
            model.addAttribute("pendingJobToken", job.token());
            model.addAttribute("pendingJobCourseId", job.courseId());
            return;
        }
        session.removeAttribute(SESSION_JOB_ATTR);
        if (job.errorMessage() != null) {
            model.addAttribute("aiBannerError", job.errorMessage());
        } else if (job.result() != null) {
            session.setAttribute(SESSION_PREVIEW_ATTR, job.result());
        }
    }

    private static void populatePreviewList(HttpSession session, Model model) {
        @SuppressWarnings("unchecked")
        List<SuggestionProposal> previewRaw = (List<SuggestionProposal>) session.getAttribute(SESSION_PREVIEW_ATTR);
        if (previewRaw == null || previewRaw.isEmpty()) {
            return;
        }
        List<PreviewProposalView> preview = new ArrayList<>();
        for (int i = 0; i < previewRaw.size(); i++) {
            SuggestionProposal p = previewRaw.get(i);
            preview.add(new PreviewProposalView(i, p, SearchLinkBuilder.buildUrl(p.kind(), p.keywords(), p.title())));
        }
        model.addAttribute("previewList", preview);
    }

    @PostMapping("/minta")
    public String requestSuggestions(
            Authentication authentication,
            @RequestParam Long courseId,
            @RequestParam(required = false) Long materialId,
            @RequestParam(defaultValue = "ALL") String mode,
            HttpSession session,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        SuggestionKind only = "LATIHAN".equalsIgnoreCase(mode) ? SuggestionKind.LATIHAN : null;
        try {
            session.removeAttribute(SESSION_PREVIEW_ATTR);
            CompletableFuture<List<SuggestionProposal>> future = studySuggestionUseCase.suggestAsync(
                    principal.toDomainUser(), courseId, materialId, only
            );
            String token = UUID.randomUUID().toString();
            session.setAttribute(SESSION_JOB_ATTR, new SuggestionSessionJob(token, courseId, future));
        } catch (DomainValidationException | ForbiddenActionException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return "redirect:/saran-belajar?courseId=" + courseId + (materialId != null ? "&materialId=" + materialId : "");
    }

    @GetMapping("/status")
    public ResponseEntity<String> pollStatus(@RequestParam String token, HttpSession session) {
        Object jobObj = session.getAttribute(SESSION_JOB_ATTR);
        boolean done = !(jobObj instanceof SuggestionSessionJob job) || !job.token().equals(token) || job.isDone();
        String body = "<div data-job-done=\"" + done + "\"></div>";
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(body);
    }

    @PostMapping("/simpan")
    public String saveChosen(
            Authentication authentication,
            @RequestParam Long courseId,
            @RequestParam(value = "chosenIndex", required = false) List<Integer> chosenIndex,
            HttpSession session,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            @SuppressWarnings("unchecked")
            List<SuggestionProposal> preview = (List<SuggestionProposal>) session.getAttribute(SESSION_PREVIEW_ATTR);
            List<SuggestionProposal> picked = new ArrayList<>();
            if (preview != null && chosenIndex != null) {
                for (Integer idx : chosenIndex) {
                    if (idx != null && idx >= 0 && idx < preview.size()) {
                        picked.add(preview.get(idx));
                    }
                }
            }
            int saved = studySuggestionUseCase.save(principal.toDomainUser(), courseId, picked);
            session.removeAttribute(SESSION_PREVIEW_ATTR);
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS,
                    saved > 0 ? saved + " saran belajar berhasil disimpan." : "Semua saran yang dipilih sudah tersimpan sebelumnya.");
        } catch (DomainValidationException | ForbiddenActionException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return "redirect:/saran-belajar?courseId=" + courseId;
    }

    @PostMapping("/{id}/hapus")
    public String deleteSaved(
            Authentication authentication,
            @PathVariable Long id,
            @RequestParam(required = false) Long courseId,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            studySuggestionUseCase.delete(principal.toDomainUser(), id);
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Saran belajar berhasil dihapus.");
        } catch (DomainValidationException | ForbiddenActionException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return "redirect:/saran-belajar" + (courseId != null ? "?courseId=" + courseId : "");
    }
}
