package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AuditLog;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.UploadedFile;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.AuthUseCase;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.ProfileUseCase;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.UserAdminUseCase;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

@Controller
public class ProfileController {
    private static final String REDIRECT_PROFILE = "redirect:/profile";
    private static final String ATTR_TOAST_SUCCESS = "toastSuccess";
    private static final String ATTR_TOAST_ERROR = "toastError";

    public record AuditRowView(String actionLabel, String actorUsername, String detail, String timestampText) {
    }

    private final AuthUseCase authUseCase;
    private final UserAdminUseCase userAdminUseCase;
    private final ProfileUseCase profileUseCase;
    private final UserRepository userRepository;
    private final SecurityContextRepository securityContextRepository;

    public ProfileController(
            AuthUseCase authUseCase,
            UserAdminUseCase userAdminUseCase,
            ProfileUseCase profileUseCase,
            UserRepository userRepository,
            SecurityContextRepository securityContextRepository
    ) {
        this.authUseCase = authUseCase;
        this.userAdminUseCase = userAdminUseCase;
        this.profileUseCase = profileUseCase;
        this.userRepository = userRepository;
        this.securityContextRepository = securityContextRepository;
    }

    @GetMapping("/profile")
    public String profile(
            Authentication authentication,
            @RequestParam(required = false) String wajibGanti,
            Model model
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        ProfileUseCase.ProfileDetails details = profileUseCase.loadProfile(principal.id());
        List<AuditLog> logs = userAdminUseCase.listRecentAudit(principal.toDomainUser(), 10);
        List<AuditRowView> auditViews = logs.stream()
                .map(l -> new AuditRowView(
                        Formatters.auditActionLabel(l.action()),
                        l.actorUsername(),
                        l.detail(),
                        Formatters.timestamp(l.createdAt())
                ))
                .toList();

        model.addAttribute("profile", details);
        model.addAttribute("mustChangeWarning", details.user().mustChangePassword() || wajibGanti != null);
        model.addAttribute("allRoles", Role.values());
        model.addAttribute("auditLogs", auditViews);
        return "profile/index";
    }

    @PostMapping("/profile")
    public String updateProfile(
            Authentication authentication,
            @RequestParam(defaultValue = "") String displayName,
            @RequestParam(defaultValue = "") String email,
            @RequestParam(defaultValue = "") String phone,
            @RequestParam(defaultValue = "") String address,
            HttpServletRequest request,
            HttpServletResponse response,
            RedirectAttributes redirectAttributes
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            User updated = profileUseCase.saveProfile(principal.id(), displayName, email, phone, address);
            refreshPrincipal(updated, request, response);
            redirectAttributes.addFlashAttribute(ATTR_TOAST_SUCCESS, "Data profil berhasil disimpan.");
        } catch (DomainValidationException ex) {
            redirectAttributes.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return REDIRECT_PROFILE;
    }

    @PostMapping("/profile/foto")
    public String uploadPhoto(
            Authentication authentication,
            @RequestParam("photo") MultipartFile photo,
            HttpServletRequest request,
            HttpServletResponse response,
            RedirectAttributes redirectAttributes
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        try {
            UploadedFile uploaded = new UploadedFile(
                    photo.getOriginalFilename(),
                    photo.getSize(),
                    () -> {
                        try {
                            return photo.getInputStream();
                        } catch (IOException ex) {
                            throw new UncheckedIOException(ex);
                        }
                    }
            );
            User updated = profileUseCase.savePhoto(principal.id(), uploaded);
            refreshPrincipal(updated, request, response);
            redirectAttributes.addFlashAttribute(ATTR_TOAST_SUCCESS, "Foto profil berhasil diperbarui.");
        } catch (DomainValidationException ex) {
            redirectAttributes.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return REDIRECT_PROFILE;
    }

    @PostMapping("/profile/password")
    public String changePassword(
            Authentication authentication,
            @RequestParam(defaultValue = "") String currentPassword,
            @RequestParam(defaultValue = "") String newPassword,
            @RequestParam(defaultValue = "") String confirmPassword,
            HttpServletRequest request,
            HttpServletResponse response,
            RedirectAttributes redirectAttributes
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        if (!newPassword.equals(confirmPassword)) {
            redirectAttributes.addFlashAttribute(ATTR_TOAST_ERROR, "Konfirmasi kata sandi baru tidak cocok.");
            return REDIRECT_PROFILE;
        }
        try {
            authUseCase.changePassword(
                    principal.id(),
                    principal.username(),
                    principal.role(),
                    currentPassword,
                    newPassword
            );
            userRepository.findById(principal.id()).ifPresent(u -> refreshPrincipal(u, request, response));
            redirectAttributes.addFlashAttribute(ATTR_TOAST_SUCCESS, "Kata sandi berhasil diperbarui.");
        } catch (DomainValidationException ex) {
            redirectAttributes.addFlashAttribute(ATTR_TOAST_ERROR, ex.getMessage());
        }
        return REDIRECT_PROFILE;
    }

    private void refreshPrincipal(User user, HttpServletRequest request, HttpServletResponse response) {
        SatiPrincipal refreshed = SatiPrincipal.from(user);
        Authentication auth = new UsernamePasswordAuthenticationToken(refreshed, null, refreshed.getAuthorities());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }
}
