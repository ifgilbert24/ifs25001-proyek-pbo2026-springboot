package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.CourseRepository;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.MasterDataUseCase;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/jadwal")
public class ScheduleController {
    private static final String REDIRECT_SCHEDULE = "redirect:/jadwal";
    private static final String ATTR_TOAST_SUCCESS = "toastSuccess";
    private static final String ATTR_TOAST_ERROR = "toastError";

    public record DayColumnView(int dayNumber, String dayName, List<MasterDataUseCase.ScheduleRow> items) {
    }

    private final MasterDataUseCase masterDataUseCase;
    private final CourseRepository courseRepository;

    public ScheduleController(MasterDataUseCase masterDataUseCase, CourseRepository courseRepository) {
        this.masterDataUseCase = masterDataUseCase;
        this.courseRepository = courseRepository;
    }

    @GetMapping
    public String list(Authentication authentication, Model model) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        List<MasterDataUseCase.ScheduleRow> rows = masterDataUseCase.scheduleFor(principal.toDomainUser());

        Map<Integer, List<MasterDataUseCase.ScheduleRow>> byDay = new LinkedHashMap<>();
        for (int d = 1; d <= 6; d++) {
            final int day = d;
            byDay.put(day, rows.stream().filter(r -> r.schedule().dayOfWeek() == day).toList());
        }
        List<DayColumnView> weekColumns = byDay.entrySet().stream()
                .map(e -> new DayColumnView(e.getKey(), Formatters.dayLabel(e.getKey()), e.getValue()))
                .toList();

        model.addAttribute("rows", rows);
        model.addAttribute("weekColumns", weekColumns);
        model.addAttribute("isAdmin", principal.role() == Role.ADMIN);
        if (principal.role() == Role.ADMIN) {
            model.addAttribute("allCourses", courseRepository.findAllOrdered());
        }
        model.addAttribute("dayNames", List.of(
                new DayOption(1, "Senin"),
                new DayOption(2, "Selasa"),
                new DayOption(3, "Rabu"),
                new DayOption(4, "Kamis"),
                new DayOption(5, "Jumat"),
                new DayOption(6, "Sabtu")
        ));
        return "admin/schedules";
    }

    public record DayOption(int value, String label) {
    }

    @PostMapping
    public String create(
            Authentication authentication,
            @RequestParam Long courseId,
            @RequestParam int dayOfWeek,
            @RequestParam String startTime,
            @RequestParam String endTime,
            @RequestParam(defaultValue = "") String room,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            masterDataUseCase.saveSchedule(
                    principal.toDomainUser(), null, courseId, dayOfWeek,
                    parseTime(startTime), parseTime(endTime), room
            );
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Jadwal kuliah berhasil disimpan.");
        } catch (DomainValidationException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
            ra.addFlashAttribute("formOpen", true);
        }
        return REDIRECT_SCHEDULE;
    }

    @PostMapping("/{id}/ubah")
    public String update(
            Authentication authentication,
            @PathVariable Long id,
            @RequestParam Long courseId,
            @RequestParam int dayOfWeek,
            @RequestParam String startTime,
            @RequestParam String endTime,
            @RequestParam(defaultValue = "") String room,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            masterDataUseCase.saveSchedule(
                    principal.toDomainUser(), id, courseId, dayOfWeek,
                    parseTime(startTime), parseTime(endTime), room
            );
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Jadwal kuliah berhasil diperbarui.");
        } catch (DomainValidationException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return REDIRECT_SCHEDULE;
    }

    @PostMapping("/{id}/hapus")
    public String delete(Authentication authentication, @PathVariable Long id, RedirectAttributes ra) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            masterDataUseCase.deleteSchedule(principal.toDomainUser(), id);
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Jadwal kuliah berhasil dihapus.");
        } catch (DomainValidationException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return REDIRECT_SCHEDULE;
    }

    private LocalTime parseTime(String raw) {
        try {
            return LocalTime.parse(raw == null ? "" : raw.trim());
        } catch (Exception ex) {
            throw new DomainValidationException("Format jam harus HH:MM (contoh 08:00).");
        }
    }
}
