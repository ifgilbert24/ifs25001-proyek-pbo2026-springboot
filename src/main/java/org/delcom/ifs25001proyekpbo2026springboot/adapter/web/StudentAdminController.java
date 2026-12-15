package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DuplicateUsernameException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StudyProgram;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.MasterDataUseCase;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.UserAdminUseCase;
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
@RequestMapping("/mahasiswa")
public class StudentAdminController {
    private static final String REDIRECT_STUDENTS = "redirect:/mahasiswa";
    private static final String ATTR_TOAST_SUCCESS = "toastSuccess";
    private static final String ATTR_TOAST_ERROR = "toastError";

    private final MasterDataUseCase masterDataUseCase;

    public StudentAdminController(MasterDataUseCase masterDataUseCase) {
        this.masterDataUseCase = masterDataUseCase;
    }

    @GetMapping
    public String list(
            Authentication authentication,
            @RequestParam(defaultValue = "") String q,
            Model model
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        model.addAttribute("rows", masterDataUseCase.listStudents(principal.toDomainUser(), q));
        model.addAttribute("studyPrograms", StudyProgram.values());
        model.addAttribute("query", q);
        return "admin/students";
    }

    @PostMapping
    public String create(
            Authentication authentication,
            @RequestParam(defaultValue = "") String username,
            @RequestParam(defaultValue = "") String nim,
            @RequestParam(defaultValue = "") String displayName,
            @RequestParam(defaultValue = "") String email,
            @RequestParam(defaultValue = "") String prodi,
            @RequestParam(defaultValue = "2025") int entryYear,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            UserAdminUseCase.CreatedUser created = masterDataUseCase.createStudent(
                    principal.toDomainUser(),
                    new MasterDataUseCase.StudentForm(username, nim, displayName, email, prodi, entryYear)
            );
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Mahasiswa '" + created.user().displayName() + "' berhasil disimpan.");
            ra.addFlashAttribute("issuedUsername", created.user().username());
            ra.addFlashAttribute("issuedPassword", created.temporaryPassword());
        } catch (DomainValidationException | DuplicateUsernameException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
            ra.addFlashAttribute("formOpen", true);
        }
        return REDIRECT_STUDENTS;
    }

    @PostMapping("/{id}/ubah")
    public String update(
            Authentication authentication,
            @PathVariable Long id,
            @RequestParam(defaultValue = "") String nim,
            @RequestParam(defaultValue = "") String displayName,
            @RequestParam(defaultValue = "") String email,
            @RequestParam(defaultValue = "") String prodi,
            @RequestParam(defaultValue = "2025") int entryYear,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            masterDataUseCase.updateStudent(
                    principal.toDomainUser(),
                    id,
                    new MasterDataUseCase.StudentForm("placeholder", nim, displayName, email, prodi, entryYear)
            );
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Data mahasiswa berhasil diperbarui.");
        } catch (DomainValidationException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return REDIRECT_STUDENTS;
    }

    @PostMapping("/{id}/hapus")
    public String delete(Authentication authentication, @PathVariable Long id, RedirectAttributes ra) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            masterDataUseCase.deleteStudent(principal.toDomainUser(), id);
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Data mahasiswa berhasil dihapus.");
        } catch (DomainValidationException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return REDIRECT_STUDENTS;
    }
}
