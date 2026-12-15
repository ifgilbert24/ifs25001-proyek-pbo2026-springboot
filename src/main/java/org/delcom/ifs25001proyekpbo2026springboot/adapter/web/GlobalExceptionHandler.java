package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import jakarta.servlet.http.HttpServletResponse;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ForbiddenActionException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ResourceNotFoundException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@ControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public String handleNotFound(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        return "error/404";
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public String handleTypeMismatch(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        return "error/404";
    }

    @ExceptionHandler(ForbiddenActionException.class)
    public String handleForbidden(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        return "error/403";
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String handleMaxUpload(RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("toastError", "Ukuran berkas melebihi batas maksimal 25 MB.");
        return "redirect:/";
    }
}
