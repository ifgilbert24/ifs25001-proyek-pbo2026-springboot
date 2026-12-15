package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DuplicateUsernameException;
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
@RequestMapping("/dosen")
public class LecturerAdminController {
    private static final String REDIRECT_LECTURERS = "redirect:/dosen";
    private static final String ATTR_TOAST_SUCCESS = "toastSuccess";
    private static final String ATTR_TOAST_ERROR = "toastError";

    private final MasterDataUseCase masterDataUseCase;

    public LecturerAdminController(MasterDataUseCase masterDataUseCase) {
        this.masterDataUseCase = masterDataUseCase;
    }

    @GetMapping
    public String list(
            Authentication authentication,
            @RequestParam(defaultValue = "") String q,
            Model model
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        model.addAttribute("rows", masterDataUseCase.listLecturers(principal.toDomainUser(), q));
        model.addAttribute("query", q);
        return "admin/lecturers";
    }

    @PostMapping
    public String create(
            Authentication authentication,
            @RequestParam(defaultValue = "") String nidn,
            @RequestParam(defaultValue = "") String displayName,
            @RequestParam(defaultValue = "") String email,
            @RequestParam(defaultValue = "") String expertise,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            UserAdminUseCase.CreatedUser created = masterDataUseCase.createLecturer(
                    principal.toDomainUser(),
                    new MasterDataUseCase.LecturerForm(nidn, displayName, email, expertise)
            );
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Dosen '" + created.user().displayName() + "' berhasil disimpan.");
            ra.addFlashAttribute("issuedUsername", created.user().username());
            ra.addFlashAttribute("issuedPassword", created.temporaryPassword());
        } catch (DomainValidationException | DuplicateUsernameException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
            ra.addFlashAttribute("formOpen", true);
        }
        return REDIRECT_LECTURERS;
    }

    @PostMapping("/{id}/ubah")
    public String update(
            Authentication authentication,
            @PathVariable Long id,
            @RequestParam(defaultValue = "") String nidn,
            @RequestParam(defaultValue = "") String displayName,
            @RequestParam(defaultValue = "") String email,
            @RequestParam(defaultValue = "") String expertise,
            RedirectAttributes ra
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            masterDataUseCase.updateLecturer(
                    principal.toDomainUser(),
                    id,
                    new MasterDataUseCase.LecturerForm(nidn, displayName, email, expertise)
            );
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Data dosen berhasil diperbarui.");
        } catch (DomainValidationException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return REDIRECT_LECTURERS;
    }

    @PostMapping("/{id}/hapus")
    public String delete(Authentication authentication, @PathVariable Long id, RedirectAttributes ra) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            masterDataUseCase.deleteLecturer(principal.toDomainUser(), id);
            ra.addFlashAttribute(ATTR_TOAST_SUCCESS, "Data dosen berhasil dihapus.");
        } catch (DomainValidationException ex) {
            ra.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return REDIRECT_LECTURERS;
    }
}
