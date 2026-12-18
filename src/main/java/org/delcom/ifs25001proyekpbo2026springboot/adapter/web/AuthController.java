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
import org.springframework.web.bind.annotation.ModelAttribute;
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

    private static final String TAB_DOSEN = "dosen";
    private static final String TAB_MAHASISWA = "mahasiswa";

    public static class RegisterForm {
        private String accountType = "MAHASISWA";
        private String studyProgram = StudyProgram.INFORMATIKA.name();
        private String username = "";
        private String nim = "";
        private String nidn = "";
        private String displayName = "";
        private String email = "";
        private String entryYear = "2025";
        private String expertise = "";
        private String password = "";
        private String confirmPassword = "";

        public String getAccountType() { return accountType; }
        public void setAccountType(String accountType) { this.accountType = accountType; }
        public String getStudyProgram() { return studyProgram; }
        public void setStudyProgram(String studyProgram) { this.studyProgram = studyProgram; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public String getNim() { return nim; }
        public void setNim(String nim) { this.nim = nim; }
        public String getNidn() { return nidn; }
        public void setNidn(String nidn) { this.nidn = nidn; }
        public String getDisplayName() { return displayName; }
        public void setDisplayName(String displayName) { this.displayName = displayName; }
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
        public String getEntryYear() { return entryYear; }
        public void setEntryYear(String entryYear) { this.entryYear = entryYear; }
        public String getExpertise() { return expertise; }
        public void setExpertise(String expertise) { this.expertise = expertise; }
        public String getPassword() { return password; }
        public void setPassword(String password) { this.password = password; }
        public String getConfirmPassword() { return confirmPassword; }
        public void setConfirmPassword(String confirmPassword) { this.confirmPassword = confirmPassword; }
    }

    @GetMapping("/register")
    public String registerPage(
            Authentication authentication,
            @RequestParam(defaultValue = TAB_MAHASISWA) String tab,
            Model model
    ) {
        if (isSignedIn(authentication)) {
            return REDIRECT_HOME;
        }
        String activeTab = TAB_DOSEN.equalsIgnoreCase(tab) ? TAB_DOSEN : TAB_MAHASISWA;
        populateRegisterDefaults(model, activeTab, new RegisterForm());
        return "auth/register";
    }

    @PostMapping("/register")
    public String registerSubmit(@ModelAttribute RegisterForm form, Model model) {
        boolean isDosen = Role.DOSEN.name().equalsIgnoreCase(form.getAccountType().trim());
        try {
            if (isDosen) {
                authUseCase.registerLecturer(
                        form.getNidn(), form.getDisplayName(), form.getEmail(), form.getExpertise(),
                        form.getPassword(), form.getConfirmPassword()
                );
            } else {
                authUseCase.registerStudent(
                        new AuthUseCase.StudentRegistration(
                                form.getUsername(), form.getNim(), form.getDisplayName(),
                                form.getEmail(), form.getStudyProgram(), form.getEntryYear()
                        ),
                        form.getPassword(),
                        form.getConfirmPassword()
                );
            }
            return "redirect:/login?registered=1";
        } catch (DomainValidationException | DuplicateUsernameException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateRegisterDefaults(model, isDosen ? TAB_DOSEN : TAB_MAHASISWA, form);
            return "auth/register";
        }
    }

    private void populateRegisterDefaults(Model model, String activeTab, RegisterForm form) {
        String selectedProdi = form.getStudyProgram().isBlank()
                ? StudyProgram.INFORMATIKA.name()
                : form.getStudyProgram();
        model.addAttribute("studyPrograms", StudyProgram.values());
        model.addAttribute("activeTab", activeTab);
        model.addAttribute("username", form.getUsername());
        model.addAttribute("email", form.getEmail());
        model.addAttribute("displayName", form.getDisplayName());
        model.addAttribute("nim", form.getNim());
        model.addAttribute("selectedProdi", selectedProdi);
        model.addAttribute("entryYear", form.getEntryYear());
        model.addAttribute("nidn", form.getNidn());
        model.addAttribute("expertise", form.getExpertise());
    }

    private boolean isSignedIn(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof SatiPrincipal;
    }
}
