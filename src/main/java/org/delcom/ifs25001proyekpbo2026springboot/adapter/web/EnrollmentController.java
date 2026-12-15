package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ForbiddenActionException;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.EnrollmentUseCase;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/krs")
public class EnrollmentController {
    private static final String REDIRECT_KRS = "redirect:/krs";
    private static final String ATTR_TOAST_SUCCESS = "toastSuccess";
    private static final String ATTR_TOAST_ERROR = "toastError";

    private final EnrollmentUseCase enrollmentUseCase;

    public EnrollmentController(EnrollmentUseCase enrollmentUseCase) {
        this.enrollmentUseCase = enrollmentUseCase;
    }

    @GetMapping
    public String catalog(Authentication authentication, Model model) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        model.addAttribute("catalog", enrollmentUseCase.catalogFor(principal.toDomainUser()));
        return "krs/index";
    }

    @PostMapping("/{courseId}/ambil")
    public String enroll(Authentication authentication, @PathVariable Long courseId, RedirectAttributes ra) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            enrollmentUseCase.enroll(principal.toDomainUser(), courseId);
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Mata kuliah berhasil diambil ke KRS.");
        } catch (DomainValidationException | ForbiddenActionException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return REDIRECT_KRS;
    }

    @PostMapping("/{courseId}/batal")
    public String drop(Authentication authentication, @PathVariable Long courseId, RedirectAttributes ra) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            enrollmentUseCase.drop(principal.toDomainUser(), courseId);
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Mata kuliah berhasil dibatalkan dari KRS.");
        } catch (DomainValidationException | ForbiddenActionException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return REDIRECT_KRS;
    }
}
