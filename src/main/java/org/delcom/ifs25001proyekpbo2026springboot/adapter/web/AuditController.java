package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.UserAdminUseCase;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Controller
@RequestMapping("/audit")
public class AuditController {
    private static final ZoneId JAKARTA_ZONE = ZoneId.of("Asia/Jakarta");

    public record AuditItemView(
            String actionCode,
            String actionLabel,
            String actorUsername,
            String actorRole,
            String entityType,
            String entityId,
            String detail,
            String timestampText
    ) {
    }

    private final UserAdminUseCase userAdminUseCase;

    public AuditController(UserAdminUseCase userAdminUseCase) {
        this.userAdminUseCase = userAdminUseCase;
    }

    @GetMapping
    public String auditPage(
            Authentication authentication,
            @RequestParam(defaultValue = "") String action,
            @RequestParam(defaultValue = "") String actor,
            @RequestParam(defaultValue = "") String fromDate,
            @RequestParam(defaultValue = "") String toDate,
            @RequestParam(defaultValue = "1") int page,
            Model model
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        Instant from = parseStartOfDay(fromDate);
        Instant to = parseEndOfDay(toDate);

        UserAdminUseCase.AuditPage auditPage = userAdminUseCase.searchAudit(
                principal.toDomainUser(),
                new UserAdminUseCase.AuditFilter(action, actor, from, to),
                page
        );

        List<AuditItemView> rows = auditPage.items().stream()
                .map(a -> new AuditItemView(
                        a.action(),
                        Formatters.auditActionLabel(a.action()),
                        a.actorUsername(),
                        a.actorRole(),
                        a.entityType(),
                        a.entityId(),
                        a.detail(),
                        Formatters.timestamp(a.createdAt())
                ))
                .toList();

        model.addAttribute("rows", rows);
        model.addAttribute("auditPage", auditPage);
        model.addAttribute("actionLabels", Formatters.allAuditLabels());
        model.addAttribute("filterAction", action);
        model.addAttribute("filterActor", actor);
        model.addAttribute("filterFromDate", fromDate);
        model.addAttribute("filterToDate", toDate);
        return "admin/audit";
    }

    private Instant parseStartOfDay(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim()).atStartOfDay(JAKARTA_ZONE).toInstant();
        } catch (Exception ex) {
            return null;
        }
    }

    private Instant parseEndOfDay(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim()).plusDays(1).atStartOfDay(JAKARTA_ZONE).toInstant().minusMillis(1);
        } catch (Exception ex) {
            return null;
        }
    }
}
