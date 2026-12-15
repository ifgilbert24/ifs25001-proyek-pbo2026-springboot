package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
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

@Controller
@RequestMapping("/matkul")
public class CourseAdminController {
    private static final String REDIRECT_COURSES = "redirect:/matkul";
    private static final String ATTR_TOAST_SUCCESS = "toastSuccess";
    private static final String ATTR_TOAST_ERROR = "toastError";

    private final MasterDataUseCase masterDataUseCase;

    public CourseAdminController(MasterDataUseCase masterDataUseCase) {
        this.masterDataUseCase = masterDataUseCase;
    }

    @GetMapping
    public String list(
            Authentication authentication,
            @RequestParam(defaultValue = "") String q,
            Model model
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        model.addAttribute("rows", masterDataUseCase.listCourses(principal.toDomainUser(), q));
        model.addAttribute("lecturers", masterDataUseCase.listLecturers(principal.toDomainUser(), ""));
        model.addAttribute("query", q);
        return "admin/courses";
    }

    @PostMapping
    public String create(
            Authentication authentication,
            @RequestParam(defaultValue = "") String code,
            @RequestParam(defaultValue = "") String name,
            @RequestParam(defaultValue = "3") int credits,
            @RequestParam(defaultValue = "1") int semester,
            @RequestParam Long lecturerUserId,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            var created = masterDataUseCase.createCourse(
                    principal.toDomainUser(),
                    new MasterDataUseCase.CourseForm(code, name, credits, semester, lecturerUserId)
            );
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Mata kuliah '" + created.code() + "' berhasil disimpan.");
        } catch (DomainValidationException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
            ra.addFlashAttribute("formOpen", true);
        }
        return REDIRECT_COURSES;
    }

    @PostMapping("/{id}/ubah")
    public String update(
            Authentication authentication,
            @PathVariable Long id,
            @RequestParam(defaultValue = "") String code,
            @RequestParam(defaultValue = "") String name,
            @RequestParam(defaultValue = "3") int credits,
            @RequestParam(defaultValue = "1") int semester,
            @RequestParam Long lecturerUserId,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            masterDataUseCase.updateCourse(
                    principal.toDomainUser(),
                    id,
                    new MasterDataUseCase.CourseForm(code, name, credits, semester, lecturerUserId)
            );
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Mata kuliah berhasil diperbarui.");
        } catch (DomainValidationException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return REDIRECT_COURSES;
    }

    @PostMapping("/{id}/hapus")
    public String delete(Authentication authentication, @PathVariable Long id, RedirectAttributes ra) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            masterDataUseCase.deleteCourse(principal.toDomainUser(), id);
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Mata kuliah berhasil dihapus.");
        } catch (DomainValidationException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return REDIRECT_COURSES;
    }
}
