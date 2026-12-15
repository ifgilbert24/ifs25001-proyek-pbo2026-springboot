package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import jakarta.servlet.http.HttpServletRequest;
import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AiAnswer;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.AcademicAssistantUseCase;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;

@Controller
public class AssistantController {
    private final AcademicAssistantUseCase assistantUseCase;

    public AssistantController(AcademicAssistantUseCase assistantUseCase) {
        this.assistantUseCase = assistantUseCase;
    }

    @PostMapping("/actions/tanya")
    public Object ask(
            Authentication authentication,
            @RequestParam(defaultValue = "") String question,
            HttpServletRequest request,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        String accept = request.getHeader("Accept");
        String requestedWith = request.getHeader("X-Requested-With");
        boolean expectsJson = (accept != null && accept.contains("application/json"))
                || "fetch".equalsIgnoreCase(requestedWith);

        try {
            AiAnswer answer = assistantUseCase.ask(principal.toDomainUser(), question);
            if (expectsJson) {
                return ResponseEntity.ok(answer);
            }
            ra.addFlashAttribute("toastSuccess", answer.answer());
            return "redirect:/";
        } catch (DomainValidationException ex) {
            if (expectsJson) {
                return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
            }
            ra.addFlashAttribute("toastError", ex.getMessage());
            return "redirect:/";
        }
    }
}
