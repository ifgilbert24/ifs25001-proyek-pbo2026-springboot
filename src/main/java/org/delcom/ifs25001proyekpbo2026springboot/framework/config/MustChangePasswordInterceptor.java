package org.delcom.ifs25001proyekpbo2026springboot.framework.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class MustChangePasswordInterceptor implements HandlerInterceptor {
    private final UserRepository userRepository;

    public MustChangePasswordInterceptor(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof SatiPrincipal principal)) {
            return true;
        }
        String path = request.getRequestURI();
        if (isExempt(path)) {
            return true;
        }
        User fresh = userRepository.findById(principal.id()).orElse(null);
        if (fresh != null && fresh.mustChangePassword()) {
            response.sendRedirect("/profile?wajibGanti=1");
            return false;
        }
        return true;
    }

    private boolean isExempt(String path) {
        return path.startsWith("/profile")
                || path.startsWith("/logout")
                || path.startsWith("/css/")
                || path.startsWith("/js/")
                || path.startsWith("/fonts/")
                || path.startsWith("/img/")
                || path.startsWith("/berkas/")
                || path.equals("/favicon.svg")
                || path.equals("/robots.txt")
                || path.equals("/error")
                || path.equals("/akses-ditolak");
    }
}
