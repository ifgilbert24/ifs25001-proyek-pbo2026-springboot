package org.delcom.ifs25001proyekpbo2026springboot.adapter.ai;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

public final class FileTextExtractor {
    public static final int MAX_TEXT_CHARS = 120_000;

    private static final Set<String> TEXT_EXTENSIONS = Set.of(
            "txt", "md", "java", "py", "c", "h", "cpp", "hpp", "cs", "js", "ts",
            "jsx", "tsx", "html", "htm", "css", "json", "xml", "csv", "sql",
            "php", "kt", "go", "rs", "rb", "sh", "bat", "yml", "yaml", "ini",
            "properties", "gradle", "swift", "dart", "r", "m", "log", "tex"
    );

    private FileTextExtractor() {
    }

    public static String extractText(Path file) {
        if (file == null || !Files.isRegularFile(file)) {
            throw new DomainValidationException("Berkas tidak ditemukan.");
        }
        try {
            long size = Files.size(file);
            if (size <= 0) {
                throw new DomainValidationException("Berkas kosong (0 byte).");
            }
            String ext = extensionOf(file.getFileName().toString());
            if ("docx".equals(ext)) {
                return truncate(extractDocx(file), "Dokumen DOCX");
            }
            if ("zip".equals(ext)) {
                return truncate(extractZip(file), "Isi berkas ZIP (berkas teks/kode)");
            }
            if (TEXT_EXTENSIONS.contains(ext)) {
                byte[] bytes;
                try (InputStream in = Files.newInputStream(file)) {
                    bytes = in.readNBytes(MAX_TEXT_CHARS * 4 + 1);
                }
                return truncate(new String(bytes, StandardCharsets.UTF_8), "Isi berkas teks/kode");
            }
            throw new DomainValidationException("Format ." + ext + " tidak dapat dibaca otomatis. Silakan nilai manual.");
        } catch (DomainValidationException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new DomainValidationException("Berkas tidak dapat dibaca: " + ex.getMessage());
        }
    }

    static String extensionOf(String filename) {
        int idx = filename.lastIndexOf('.');
        return idx < 0 ? "" : filename.substring(idx + 1).toLowerCase(Locale.ROOT);
    }

    private static String truncate(String raw, String header) {
        String text = raw.replaceAll("\n{4,}", "\n\n\n").trim();
        if (text.isEmpty()) {
            throw new DomainValidationException("Tidak ada teks yang dapat dibaca dari berkas.");
        }
        String note = "";
        if (text.length() > MAX_TEXT_CHARS) {
            note = "\n\n[... DIPOTONG: " + (text.length() - MAX_TEXT_CHARS)
                    + " karakter terakhir tidak dikirim. Turunkan keyakinan.]";
            text = text.substring(0, MAX_TEXT_CHARS);
        }
        return "[" + header + "]\n" + text + note;
    }

    private static String extractDocx(Path file) throws IOException {
        String xml;
        try (ZipFile z = new ZipFile(file.toFile())) {
            ZipEntry entry = z.getEntry("word/document.xml");
            if (entry == null) {
                throw new DomainValidationException("Berkas DOCX tidak valid atau rusak.");
            }
            try (InputStream in = z.getInputStream(entry)) {
                xml = new String(in.readNBytes(20 * 1024 * 1024), StandardCharsets.UTF_8);
            }
        } catch (ZipException ex) {
            throw new DomainValidationException("Berkas DOCX tidak valid atau rusak.");
        }
        return xml.replace("</w:p>", "\n")
                .replace("<w:tab/>", "\t")
                .replace("<w:br/>", "\n")
                .replaceAll("<[^>]+>", "")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&amp;", "&");
    }

    private static String extractZip(Path file) throws IOException {
        StringBuilder sb = new StringBuilder();
        int entries = 0;
        int skipped = 0;
        try (ZipInputStream zin = new ZipInputStream(Files.newInputStream(file))) {
            ZipEntry entry;
            while ((entry = zin.getNextEntry()) != null && entries++ < 2000) {
                if (shouldProcessZipEntry(entry)) {
                    if (sb.length() >= MAX_TEXT_CHARS) {
                        break;
                    }
                    sb.append("\n===== ").append(entry.getName()).append(" =====\n")
                            .append(new String(zin.readNBytes(200_000), StandardCharsets.UTF_8));
                } else if (!entry.isDirectory() && !isIgnoredZipPath(entry.getName())) {
                    skipped++;
                }
            }
        } catch (ZipException ex) {
            throw new DomainValidationException("Berkas ZIP tidak valid atau rusak.");
        }
        if (sb.isEmpty()) {
            throw new DomainValidationException("ZIP tidak berisi berkas teks/kode yang dapat dibaca AI (" + skipped + " berkas dilewati).");
        }
        if (skipped > 0) {
            sb.append("\n\n[").append(skipped).append(" berkas non-teks di dalam ZIP tidak dikirim]");
        }
        return sb.toString();
    }

    private static boolean shouldProcessZipEntry(ZipEntry entry) {
        return !entry.isDirectory()
                && !isIgnoredZipPath(entry.getName())
                && TEXT_EXTENSIONS.contains(extensionOf(entry.getName()));
    }

    private static boolean isIgnoredZipPath(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.startsWith("__macosx/") || lower.contains(".git/") || lower.contains("node_modules/");
    }
}
