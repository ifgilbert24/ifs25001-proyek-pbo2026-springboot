package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.DashboardSummary;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.DashboardUseCase;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Controller
public class DashboardController {
    private static final ZoneId JAKARTA_ZONE = ZoneId.of("Asia/Jakarta");

    public record GradeBarView(String letter, int count, int x, int y, int width, int height) {
    }

    private final DashboardUseCase dashboardUseCase;

    public DashboardController(DashboardUseCase dashboardUseCase) {
        this.dashboardUseCase = dashboardUseCase;
    }

    @GetMapping("/")
    public String dashboard(
            Authentication authentication,
            @RequestParam(required = false) String refresh,
            Model model
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        DashboardSummary summary = dashboardUseCase.getDashboard(principal.toDomainUser(), refresh != null);

        model.addAttribute("summary", summary);
        model.addAttribute("greeting", greetingFor(LocalTime.now(JAKARTA_ZONE)));
        model.addAttribute("todayFormatted", Formatters.dateLong(LocalDate.now(JAKARTA_ZONE)));

        if (principal.role() == Role.MAHASISWA && summary.student() != null) {
            model.addAttribute("ipBars", buildIpBars(summary.student().ipPerSemester()));
            return "dashboard/mahasiswa";
        }
        if (principal.role() == Role.DOSEN && summary.lecturer() != null) {
            model.addAttribute("gradeBars", buildGradeBars(summary.lecturer().gradeDistribution()));
            return "dashboard/dosen";
        }
        if (summary.admin() != null) {
            model.addAttribute("gradeBars", buildGradeBars(summary.admin().gradeDistribution()));
        }
        return "dashboard/admin";
    }

    private static List<GradingController.IpBarView> buildIpBars(Map<Integer, Double> ipMap) {
        var entries = new ArrayList<>(ipMap.entrySet());
        List<GradingController.IpBarView> bars = new ArrayList<>();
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
            bars.add(new GradingController.IpBarView("Sem " + e.getKey(), Formatters.decimal2(ip), x, y, barWidth, Math.max(4, h)));
        }
        return bars;
    }

    private static List<GradeBarView> buildGradeBars(Map<String, Integer> dist) {
        var entries = new ArrayList<>(dist.entrySet());
        List<GradeBarView> bars = new ArrayList<>();
        int maxCount = entries.stream().mapToInt(Map.Entry::getValue).max().orElse(0);
        int baseBottom = 140;
        int maxBarHeight = 104;
        int slotWidth = 42;
        int barWidth = 26;
        for (int i = 0; i < entries.size(); i++) {
            var e = entries.get(i);
            int count = e.getValue();
            int h = maxCount == 0 ? 4 : Math.max(4, (int) Math.round(((double) count / maxCount) * maxBarHeight));
            int x = 32 + i * slotWidth + (slotWidth - barWidth) / 2;
            int y = baseBottom - h;
            bars.add(new GradeBarView(e.getKey(), count, x, y, barWidth, h));
        }
        return bars;
    }

    private String greetingFor(LocalTime now) {
        int hour = now.getHour();
        if (hour >= 4 && hour < 11) {
            return "Selamat pagi";
        }
        if (hour >= 11 && hour < 15) {
            return "Selamat siang";
        }
        if (hour >= 15 && hour < 18) {
            return "Selamat sore";
        }
        return "Selamat malam";
    }
}
