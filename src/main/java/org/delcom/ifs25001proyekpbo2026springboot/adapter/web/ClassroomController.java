package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ForbiddenActionException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.UploadedFile;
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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;

@Controller
@RequestMapping("/kelas")
public class ClassroomController {
    private static final String ATTR_TOAST_SUCCESS = "toastSuccess";
    private static final String ATTR_TOAST_ERROR = "toastError";

    private final ClassroomUseCase classroomUseCase;

    public ClassroomController(ClassroomUseCase classroomUseCase) {
        this.classroomUseCase = classroomUseCase;
    }

    @GetMapping
    public String myCourses(Authentication authentication, Model model) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        model.addAttribute("cards", classroomUseCase.myCourses(principal.toDomainUser()));
        return "classroom/index";
    }

    @GetMapping("/{courseId}")
    public String detail(
            Authentication authentication,
            @PathVariable Long courseId,
            @RequestParam(defaultValue = "materi") String tab,
            Model model
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        var detail = classroomUseCase.detail(principal.toDomainUser(), courseId);
        String activeTab = ("tugas".equalsIgnoreCase(tab) || ("peserta".equalsIgnoreCase(tab) && principal.role() != Role.MAHASISWA))
                ? tab.toLowerCase()
                : "materi";
        model.addAttribute("detail", detail);
        model.addAttribute("activeTab", activeTab);
        model.addAttribute("isTeacher", principal.role() != Role.MAHASISWA);
        model.addAttribute("isStudent", principal.role() == Role.MAHASISWA);
        return "classroom/detail";
    }

    @PostMapping("/{courseId}/materi")
    public String addMaterial(
            Authentication authentication,
            @PathVariable Long courseId,
            @RequestParam(defaultValue = "") String title,
            @RequestParam(defaultValue = "") String content,
            @RequestParam(value = "file", required = false) MultipartFile file,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            classroomUseCase.addMaterial(
                    principal.toDomainUser(),
                    courseId,
                    new ClassroomUseCase.MaterialForm(title, content),
                    toUploadedFile(file)
            );
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Materi kelas berhasil ditambahkan.");
        } catch (DomainValidationException | ForbiddenActionException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return "redirect:/kelas/" + courseId + "?tab=materi";
    }

    @PostMapping("/{courseId}/tugas")
    public String addAssignment(
            Authentication authentication,
            @PathVariable Long courseId,
            @RequestParam(defaultValue = "") String title,
            @RequestParam(defaultValue = "") String description,
            @RequestParam(defaultValue = "") String dueDate,
            @RequestParam(defaultValue = "") String rubric,
            @RequestParam(value = "file", required = false) MultipartFile file,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            LocalDate parsedDue = parseDueDate(dueDate);
            classroomUseCase.addAssignment(
                    principal.toDomainUser(),
                    courseId,
                    new ClassroomUseCase.AssignmentForm(title, description, parsedDue, rubric),
                    toUploadedFile(file)
            );
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Tugas kelas berhasil dibuat.");
        } catch (DomainValidationException | ForbiddenActionException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return "redirect:/kelas/" + courseId + "?tab=tugas";
    }

    private static LocalDate parseDueDate(String dueDate) {
        try {
            return LocalDate.parse(dueDate.trim());
        } catch (Exception ex) {
            throw new DomainValidationException("Tanggal tenggat tugas wajib diisi.");
        }
    }

    static UploadedFile toUploadedFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return null;
        }
        return new UploadedFile(
                file.getOriginalFilename(),
                file.getSize(),
                () -> {
                    try {
                        return file.getInputStream();
                    } catch (IOException ex) {
                        throw new UncheckedIOException(ex);
                    }
                }
        );
    }
}
