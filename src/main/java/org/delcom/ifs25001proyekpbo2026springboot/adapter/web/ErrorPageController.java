package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
public class ErrorPageController implements ErrorController {

    @GetMapping("/akses-ditolak")
    public String accessDenied(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        return "error/403";
    }

    @RequestMapping("/error")
    public String handleError(HttpServletRequest request, HttpServletResponse response) {
        Object statusAttr = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        if (statusAttr != null) {
            int status = Integer.parseInt(statusAttr.toString());
            response.setStatus(status);
            if (status == HttpServletResponse.SC_FORBIDDEN) {
                return "error/403";
            }
            if (status == HttpServletResponse.SC_NOT_FOUND) {
                return "error/404";
            }
        }
        return "error/error";
    }
}
