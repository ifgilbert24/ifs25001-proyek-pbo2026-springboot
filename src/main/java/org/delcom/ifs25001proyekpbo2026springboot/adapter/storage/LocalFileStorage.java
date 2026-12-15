package org.delcom.ifs25001proyekpbo2026springboot.adapter.storage;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StoredFile;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.FileStorage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Component
public class LocalFileStorage implements FileStorage {
    public static final long MAX_FILE_BYTES = 25L * 1024 * 1024;
    private static final int MAX_PHOTO_PX = 480;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "txt", "md", "java", "py", "js", "ts", "c", "cpp", "h", "cs",
            "html", "css", "sql", "json", "xml", "csv",
            "pdf", "doc", "docx", "ppt", "pptx", "zip",
            "png", "jpg", "jpeg", "webp"
    );

    private final Path root;

    public LocalFileStorage(@Value("${sati.upload-dir:uploads}") String uploadDir) {
        this.root = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    @Override
    public StoredFile saveAttachment(String category, String originalName, InputStream in, long size) {
        String safeCategory = sanitizeCategory(category);
        return saveFile(safeCategory, originalName, in, size);
    }

    @Override
    public StoredFile saveSubmission(Long assignmentId, Long studentUserId, String originalName, InputStream in, long size) {
        String category = "submissions/" + assignmentId + "/" + studentUserId;
        return saveFile(category, originalName, in, size);
    }

    private StoredFile saveFile(String relativeFolder, String originalName, InputStream in, long size) {
        if (in == null || size <= 0) {
            throw new DomainValidationException("Berkas kosong tidak dapat disimpan.");
        }
        if (size > MAX_FILE_BYTES) {
            throw new DomainValidationException("Ukuran berkas maksimal 25 MB.");
        }
        String safeName = sanitizeFilename(originalName);
        String ext = extensionOf(safeName);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new DomainValidationException("Ekstensi berkas '." + ext + "' tidak diizinkan.");
        }

        String storageKey = relativeFolder + "/" + UUID.randomUUID() + "_" + safeName;
        Path target = resolveSafePath(storageKey);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new DomainValidationException("Gagal menyimpan berkas ke penyimpanan.");
        }
        return new StoredFile(safeName, storageKey);
    }

    @Override
    public String savePhoto(Long userId, InputStream imageStream) {
        if (imageStream == null) {
            throw new DomainValidationException("Berkas gambar wajib dipilih.");
        }
        try {
            BufferedImage src = ImageIO.read(imageStream);
            if (src == null) {
                throw new DomainValidationException("Berkas bukan gambar PNG atau JPG yang valid.");
            }
            int size = Math.min(src.getWidth(), src.getHeight());
            int x = (src.getWidth() - size) / 2;
            int y = (src.getHeight() - size) / 2;
            BufferedImage square = src.getSubimage(x, y, size, size);

            int targetSize = Math.min(size, MAX_PHOTO_PX);
            BufferedImage scaled = new BufferedImage(targetSize, targetSize, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = scaled.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(square, 0, 0, targetSize, targetSize, null);
            g.dispose();

            String storageKey = "photos/" + userId + "_" + UUID.randomUUID() + ".png";
            Path target = resolveSafePath(storageKey);
            Files.createDirectories(target.getParent());
            ImageIO.write(scaled, "png", target.toFile());
            return storageKey;
        } catch (IOException ex) {
            throw new DomainValidationException("Gagal memproses foto profil.");
        }
    }

    @Override
    public Path resolve(String storageKey) {
        return resolveSafePath(storageKey);
    }

    @Override
    public void delete(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            return;
        }
        try {
            Path target = resolveSafePath(storageKey);
            Files.deleteIfExists(target);
        } catch (Exception ignored) {
            // Best-effort cleanup
        }
    }

    private Path resolveSafePath(String storageKey) {
        if (storageKey == null || storageKey.isBlank() || storageKey.contains("..")) {
            throw new DomainValidationException("Lokasi berkas tidak valid.");
        }
        Path resolved = root.resolve(storageKey).normalize();
        if (!resolved.startsWith(root)) {
            throw new DomainValidationException("Akses lokasi berkas ditolak.");
        }
        return resolved;
    }

    private static String sanitizeCategory(String category) {
        if (category == null || category.isBlank()) {
            return "misc";
        }
        String cleaned = category.replaceAll("[^A-Za-z0-9_-]", "");
        return cleaned.isEmpty() ? "misc" : cleaned;
    }

    private static String sanitizeFilename(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            throw new DomainValidationException("Nama berkas wajib ada.");
        }
        String base = Paths.get(rawName.replace('\\', '/')).getFileName().toString();
        if (base.contains("..")) {
            throw new DomainValidationException("Nama berkas tidak valid.");
        }
        String cleaned = base.replaceAll("[^A-Za-z0-9._-]", "_");
        if (cleaned.length() > 100) {
            cleaned = cleaned.substring(cleaned.length() - 100);
        }
        return cleaned;
    }

    private static String extensionOf(String filename) {
        int idx = filename.lastIndexOf('.');
        if (idx < 0 || idx == filename.length() - 1) {
            return "";
        }
        return filename.substring(idx + 1).toLowerCase(Locale.ROOT);
    }
}
