package org.delcom.ifs25001proyekpbo2026springboot.domain.service;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AiGuardrail {
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "[a-zA-Z0-9._%+-]{1,64}@[a-zA-Z0-9-]{1,63}(?:\\.[a-zA-Z0-9-]{1,63}){0,6}\\.[a-zA-Z]{2,10}"
    );
    private static final Pattern PHONE_PATTERN = Pattern.compile("\\+?\\d(?:[\\s-]?+\\d){7,15}");
    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\b\\d+(?:[.,]\\d+)?\\b");

    private static final List<String> INTEGRITY_QUESTION_TERMS = List.of(
            "kerjakan tugas", "buatkan tugas", "selesaikan tugas", "jawaban ujian",
            "kunci jawaban ujian", "bocoran soal", "jawaban kuis", "jawabkan kuis",
            "contek", "joki tugas", "tulis jawaban tugas"
    );

    private static final List<String> PRIVACY_QUESTION_TERMS = List.of(
            "nilai mahasiswa lain", "ipk teman", "ipk mahasiswa lain", "password", "kata sandi pengguna"
    );

    private static final Set<String> SAFE_COMMON_NUMBERS = Set.of(
            "0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10",
            "11", "12", "14", "24", "30", "100",
            "2025", "2026", "2027", "2028", "2029", "2030"
    );

    private static final Pattern MARKDOWN_BOLD_PATTERN = Pattern.compile("\\*\\*([^*\\n]{1,300})\\*\\*");
    private static final Pattern MARKDOWN_UNDERSCORE_PATTERN = Pattern.compile("__([^_\\n]{1,300})__");
    private static final Pattern MARKDOWN_HEADER_PATTERN = Pattern.compile("(?m)^#{1,6}\\s+");
    private static final Pattern MARKDOWN_BACKTICK_PATTERN = Pattern.compile("`([^`\\n]{1,200})`");

    private AiGuardrail() {
    }

    public static String sanitize(String raw) {
        if (raw == null) {
            return "";
        }
        String cleaned = EMAIL_PATTERN.matcher(raw).replaceAll("[email]");
        cleaned = PHONE_PATTERN.matcher(cleaned).replaceAll("[nomor]");
        return cleaned.replaceAll("[ \\t]+", " ").trim();
    }

    public static boolean isAcademicIntegrityViolation(String question) {
        if (question == null || question.isBlank()) {
            return false;
        }
        String lower = question.toLowerCase(Locale.ROOT);
        for (String term : INTEGRITY_QUESTION_TERMS) {
            if (lower.contains(term)) {
                return true;
            }
        }
        for (String term : PRIVACY_QUESTION_TERMS) {
            if (lower.contains(term)) {
                return true;
            }
        }
        return false;
    }

    public static String stripMarkdownFormatting(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String cleaned = text.replace("\u2014", ", ").replace("\r\n", "\n");
        cleaned = MARKDOWN_HEADER_PATTERN.matcher(cleaned).replaceAll("");
        cleaned = MARKDOWN_BOLD_PATTERN.matcher(cleaned).replaceAll("$1");
        cleaned = MARKDOWN_UNDERSCORE_PATTERN.matcher(cleaned).replaceAll("$1");
        cleaned = MARKDOWN_BACKTICK_PATTERN.matcher(cleaned).replaceAll("$1");
        cleaned = cleaned.replaceAll("(?m)^\\s*[-*]\\s+", "- ");
        return cleaned.trim();
    }

    public static boolean hasUngroundedNumbers(String response, String factsContext) {
        if (response == null || response.isBlank()) {
            return false;
        }
        Set<String> allowed = extractNumbers(factsContext);
        for (String num : extractNumbers(response)) {
            if (!SAFE_COMMON_NUMBERS.contains(num) && !allowed.contains(num)) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> extractNumbers(String text) {
        Set<String> numbers = new HashSet<>();
        if (text == null) {
            return numbers;
        }
        Matcher matcher = NUMBER_PATTERN.matcher(text);
        while (matcher.find()) {
            numbers.add(matcher.group().replace(".", "").replace(",", ""));
        }
        return numbers;
    }
}
