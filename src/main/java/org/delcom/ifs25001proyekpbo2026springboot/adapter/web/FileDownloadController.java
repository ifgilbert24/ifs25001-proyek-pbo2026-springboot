package org.delcom.ifs25001proyekpbo2026springboot.adapter.web;

import org.delcom.ifs25001proyekpbo2026springboot.adapter.security.SatiPrincipal;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ResourceNotFoundException;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.ClassroomUseCase;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.ProfileUseCase;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

@Controller
@RequestMapping("/berkas")
public class FileDownloadController {
    private final ClassroomUseCase classroomUseCase;
    private final ProfileUseCase profileUseCase;

    public FileDownloadController(ClassroomUseCase classroomUseCase, ProfileUseCase profileUseCase) {
        this.classroomUseCase = classroomUseCase;
        this.profileUseCase = profileUseCase;
    }

    @GetMapping("/foto/{username}")
    public ResponseEntity<Resource> profilePhoto(@PathVariable String username) {
        Path photoPath = profileUseCase.resolvePhotoForUsername(username)
                .filter(Files::exists)
                .orElseThrow(() -> new ResourceNotFoundException("Foto profil tidak ditemukan."));
        return ResponseEntity.ok()
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.IMAGE_PNG)
                .body(new FileSystemResource(photoPath));
    }

    @GetMapping("/{jenis}/{id}")
    public ResponseEntity<Resource> downloadAttachment(
            Authentication authentication,
            @PathVariable String jenis,
            @PathVariable Long id
    ) {
        SatiPrincipal principal = (SatiPrincipal) authentication.getPrincipal();
        ClassroomUseCase.AuthorizedDownload dl = classroomUseCase.authorizeFileDownload(
                principal.toDomainUser(), jenis, id
        );
        if (!Files.exists(dl.path())) {
            throw new ResourceNotFoundException("Berkas tidak ditemukan.");
        }
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(dl.originalName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(new FileSystemResource(dl.path()));
    }
}
