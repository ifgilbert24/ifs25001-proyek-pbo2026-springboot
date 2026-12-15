package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import jakarta.servlet.http.HttpServletRequest;
import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.framework.config.SatiProperties;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.List;

@ControllerAdvice
public class GlobalModelAdvice {
    private final SatiProperties properties;

    public GlobalModelAdvice(SatiProperties properties) {
        this.properties = properties;
    }

    @ModelAttribute("currentUser")
    public SatiPrincipal currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof SatiPrincipal principal) {
            return principal;
        }
        return null;
    }

    @ModelAttribute("currentPath")
    public String currentPath(HttpServletRequest request) {
        return request.getRequestURI();
    }

    @ModelAttribute("demoEnabled")
    public boolean demoEnabled() {
        return properties.isDemoEnabled();
    }

    @ModelAttribute("aiConfigured")
    public boolean aiConfigured() {
        return properties.isAiConfigured();
    }

    @ModelAttribute("dbMode")
    public String dbMode() {
        return properties.dbModeLabel();
    }

    @ModelAttribute("fmt")
    public Formatters.Helper fmt() {
        return Formatters.INSTANCE;
    }

    @ModelAttribute("assistantSuggestions")
    public List<String> assistantSuggestions() {
        SatiPrincipal principal = currentUser();
        if (principal == null) {
            return List.of();
        }
        return switch (principal.role()) {
            case MAHASISWA -> List.of(
                    "Apa jadwal kuliah saya hari ini?",
                    "Tugas apa yang tenggatnya paling dekat?",
                    "Berapa IPK dan SKS saya saat ini?"
            );
            case DOSEN -> List.of(
                    "Apa jadwal mengajar saya hari ini?",
                    "Berapa pengumpulan tugas yang menunggu persetujuan?",
                    "Mata kuliah apa saja yang saya ampu?"
            );
            case ADMIN -> List.of(
                    "Bagaimana ringkasan data akademik saat ini?",
                    "Apakah ada mata kuliah tanpa jadwal atau peserta?",
                    "Bagaimana status database dan layanan AI?"
            );
        };
    }
}
