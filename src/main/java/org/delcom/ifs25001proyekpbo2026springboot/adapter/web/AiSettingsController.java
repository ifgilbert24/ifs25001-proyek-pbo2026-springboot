package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AiConfigStore;
import org.delcom.ifs25001proyekpbo2026springboot.framework.config.SatiProperties;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.AiSettingsUseCase;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/pengaturan-ai")
public class AiSettingsController {
    private static final String REDIRECT_SETTINGS = "redirect:/pengaturan-ai";
    private static final String FLASH_SUCCESS = "toastSuccess";
    private static final String FLASH_ERROR = "toastError";

    private final AiSettingsUseCase aiSettingsUseCase;
    private final SatiProperties properties;

    public AiSettingsController(AiSettingsUseCase aiSettingsUseCase, SatiProperties properties) {
        this.aiSettingsUseCase = aiSettingsUseCase;
        this.properties = properties;
    }

    @GetMapping
    public String page(Authentication authentication, Model model) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        model.addAttribute("status", aiSettingsUseCase.status(principal.toDomainUser(), snapshot()));
        return "admin/ai-settings";
    }

    @PostMapping
    public String save(
            Authentication authentication,
            @RequestParam(defaultValue = "") String endpoint,
            @RequestParam(defaultValue = "") String apiKey,
            @RequestParam(defaultValue = "") String modelName,
            @RequestParam(defaultValue = "false") boolean vision,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            AiConfigStore.StoredAiConfig saved = aiSettingsUseCase.saveConfig(
                    principal.toDomainUser(),
                    endpoint,
                    apiKey,
                    modelName,
                    vision,
                    properties.getAiKey()
            );
            properties.applyDbAiConfig(saved.endpoint(), saved.apiKey(), saved.model(), saved.vision());
            ra.addFlashAttribute(FLASH_SUCCESS, "Konfigurasi AI berhasil disimpan terenkripsi dan langsung aktif.");
        } catch (DomainValidationException ex) {
            ra.addFlashAttribute(FLASH_ERROR, ex.getMessage());
        }
        return REDIRECT_SETTINGS;
    }

    @PostMapping("/hapus")
    public String clear(Authentication authentication, RedirectAttributes ra) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        aiSettingsUseCase.clearConfig(principal.toDomainUser());
        properties.applyDbAiConfig("", "", "", false);
        ra.addFlashAttribute(FLASH_SUCCESS, "Konfigurasi AI yang tersimpan di basis data telah dihapus.");
        return REDIRECT_SETTINGS;
    }

    @PostMapping("/uji")
    public String testConnection(Authentication authentication, RedirectAttributes ra) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            AiSettingsUseCase.AiTestResult result = aiSettingsUseCase.testConnection(principal.toDomainUser(), snapshot());
            ra.addFlashAttribute(result.success() ? FLASH_SUCCESS : FLASH_ERROR, result.message());
        } catch (DomainValidationException ex) {
            ra.addFlashAttribute(FLASH_ERROR, ex.getMessage());
        }
        return REDIRECT_SETTINGS;
    }

    private AiSettingsUseCase.AiConfigSnapshot snapshot() {
        return new AiSettingsUseCase.AiConfigSnapshot(
                properties.isAiConfigured(),
                properties.isEnvAiConfigured(),
                properties.getAiEndpoint(),
                properties.getAiKey(),
                properties.getAiModel(),
                properties.isAiVision()
        );
    }
}
