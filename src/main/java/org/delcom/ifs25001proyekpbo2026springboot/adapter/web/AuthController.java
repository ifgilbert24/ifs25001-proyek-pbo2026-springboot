package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DuplicateUsernameException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StudyProgram;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;
import org.delcom.ifs25001proyekpbo2026springboot.framework.config.SatiProperties;
import org.delcom.ifs25001proyekpbo2026springboot.framework.config.SecurityConfig;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.AuthUseCase;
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

import java.util.Locale;

@Controller
public class AuthController {
    private static final String REDIRECT_HOME = "redirect:/";

    private final AuthUseCase authUseCase;
    private final UserRepository userRepository;
    private final SatiProperties properties;
    private final SecurityContextRepository securityContextRepository;

    public AuthController(
            AuthUseCase authUseCase,
            UserRepository userRepository,
            SatiProperties properties,
            SecurityContextRepository securityContextRepository
    ) {
        this.authUseCase = authUseCase;
        this.userRepository = userRepository;
        this.properties = properties;
        this.securityContextRepository = securityContextRepository;
    }

    @GetMapping("/login")
    public String loginPage(
            Authentication authentication,
            HttpSession session,
            @RequestParam(required = false) String loggedout,
            @RequestParam(required = false) String registered,
            @RequestParam(required = false) String expired,
            Model model
    ) {
        if (isSignedIn(authentication)) {
            return REDIRECT_HOME;
        }

        Object loginError = session.getAttribute(SecurityConfig.LOGIN_ERROR_ATTR);
        if (loginError instanceof String message && !message.isBlank()) {
            model.addAttribute("errorMessage", message);
            session.removeAttribute(SecurityConfig.LOGIN_ERROR_ATTR);
        }

        Object lockedFlag = session.getAttribute(SecurityConfig.LOGIN_LOCKED_ATTR);
        boolean isLocked = Boolean.TRUE.equals(lockedFlag);
        session.removeAttribute(SecurityConfig.LOGIN_LOCKED_ATTR);
        model.addAttribute("loginLocked", isLocked);

        Object lastUser = session.getAttribute(SecurityConfig.LOGIN_LAST_USER_ATTR);
        model.addAttribute("lastUsername", lastUser instanceof String s ? s : "");
        session.removeAttribute(SecurityConfig.LOGIN_LAST_USER_ATTR);

        if (loggedout != null) {
            model.addAttribute("infoMessage", "Anda sudah keluar dari SATI.");
        }
        if (expired != null) {
            model.addAttribute("infoMessage", "Sesi berakhir, silakan masuk lagi.");
        }
        if (registered != null) {
            model.addAttribute("successMessage", "Akun berhasil dibuat. Silakan masuk.");
        }

        return "auth/login";
    }

    @PostMapping("/login/demo")
    public String demoLogin(
            @RequestParam(defaultValue = "MAHASISWA") String role,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        if (!properties.isDemoEnabled()) {
            return "redirect:/login";
        }

        String targetUsername = switch (role.trim().toUpperCase(Locale.ROOT)) {
            case "DOSEN" -> "0401018801";
            case "ADMIN" -> User.normalizeUsername(properties.getRootUsername());
            default -> "ifs25001";
        };

        User demoUser = userRepository.findByUsername(targetUsername).orElse(null);
        if (demoUser == null || !demoUser.active()) {
            return "redirect:/login?error=1";
        }

        SatiPrincipal principal = SatiPrincipal.from(demoUser);
        Authentication auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);

        authUseCase.recordLoginSuccess(demoUser.username(), demoUser.role(), request.getRemoteAddr());
        return REDIRECT_HOME;
    }

    @GetMapping("/register")
    public String registerPage(
            Authentication authentication,
            @RequestParam(defaultValue = "mahasiswa") String tab,
            Model model
    ) {
        if (isSignedIn(authentication)) {
            return REDIRECT_HOME;
        }
        populateRegisterDefaults(model, "dosen".equalsIgnoreCase(tab) ? "dosen" : "mahasiswa",
                "", "", "", "", StudyProgram.INFORMATIKA.name(), "2025", "", "");
        return "auth/register";
    }

    @PostMapping("/register")
    public String registerSubmit(
            @RequestParam(defaultValue = "MAHASISWA") String accountType,
            @RequestParam(defaultValue = "") String studyProgram,
            @RequestParam(defaultValue = "") String username,
            @RequestParam(defaultValue = "") String nim,
            @RequestParam(defaultValue = "") String nidn,
            @RequestParam(defaultValue = "") String displayName,
            @RequestParam(defaultValue = "") String email,
            @RequestParam(defaultValue = "2025") String entryYear,
            @RequestParam(defaultValue = "") String expertise,
            @RequestParam(defaultValue = "") String password,
            @RequestParam(defaultValue = "") String confirmPassword,
            Model model
    ) {
        boolean isDosen = Role.DOSEN.name().equalsIgnoreCase(accountType.trim());
        try {
            if (isDosen) {
                authUseCase.registerLecturer(nidn, displayName, email, expertise, password, confirmPassword);
            } else {
                authUseCase.registerStudent(username, nim, displayName, email, studyProgram, entryYear, password, confirmPassword);
            }
            return "redirect:/login?registered=1";
        } catch (DomainValidationException | DuplicateUsernameException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateRegisterDefaults(
                    model,
                    isDosen ? "dosen" : "mahasiswa",
                    username,
                    email,
                    displayName,
                    nim,
                    studyProgram.isBlank() ? StudyProgram.INFORMATIKA.name() : studyProgram,
                    entryYear,
                    nidn,
                    expertise
            );
            return "auth/register";
        }
    }

    private void populateRegisterDefaults(
            Model model,
            String activeTab,
            String username,
            String email,
            String displayName,
            String nim,
            String selectedProdi,
            String entryYear,
            String nidn,
            String expertise
    ) {
        model.addAttribute("studyPrograms", StudyProgram.values());
        model.addAttribute("activeTab", activeTab);
        model.addAttribute("username", username);
        model.addAttribute("email", email);
        model.addAttribute("displayName", displayName);
        model.addAttribute("nim", nim);
        model.addAttribute("selectedProdi", selectedProdi);
        model.addAttribute("entryYear", entryYear);
        model.addAttribute("nidn", nidn);
        model.addAttribute("expertise", expertise);
    }

    private boolean isSignedIn(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof SatiPrincipal;
    }
}
