package org.delcom.ifs25001proyekpbo2026springboot.adapter.ai;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AiGradeResult;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SuggestionKind;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SuggestionProposal;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class AiJsonParser {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    static final int MAX_ITEMS = 10;
    static final int MAX_TITLE = 120;
    static final int MAX_TOPIC = 80;
    static final int MAX_KEYWORDS = 100;
    static final int MAX_REASON = 300;
    static final int MAX_EXERCISE = 2500;

    private AiJsonParser() {
    }

    public static AiGradeResult parseGradeResult(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new DomainValidationException("AI tidak memberikan jawaban penilaian.");
        }
        String cleaned = stripFences(raw);
        int start = cleaned.indexOf('{');
        int end = cleaned.lastIndexOf('}');
        if (start < 0 || end < start) {
            throw new DomainValidationException("Jawaban AI tidak berformat JSON objek.");
        }
        try {
            JsonNode root = MAPPER.readTree(cleaned.substring(start, end + 1));
            JsonNode scoreNode = root.path("skor");
            if (!scoreNode.isNumber()) {
                throw new DomainValidationException("Jawaban AI tidak memuat skor angka.");
            }
            double rawScore = scoreNode.asDouble();
            if (Double.isNaN(rawScore) || Double.isInfinite(rawScore)) {
                throw new DomainValidationException("Skor AI tidak valid.");
            }
            double score = Math.round(Math.max(0.0, Math.min(100.0, rawScore)) * 10.0) / 10.0;

            String confidence = root.path("keyakinan").asString("sedang").trim().toLowerCase(Locale.ROOT);
            if (confidence.isEmpty()) {
                confidence = "sedang";
            }
            String feedback = root.path("umpan_balik").asString("").trim();

            StringBuilder breakdown = new StringBuilder();
            JsonNode criteria = root.path("kriteria");
            if (criteria.isArray()) {
                for (JsonNode c : criteria) {
                    if (!c.isObject()) {
                        continue;
                    }
                    String name = c.path("nama").asString("Kriteria");
                    breakdown.append("- ").append(name);
                    if (c.path("skor").isNumber()) {
                        breakdown.append(": ").append(formatNum(c.path("skor").asDouble()));
                        if (c.path("maks").isNumber()) {
                            breakdown.append(" / ").append(formatNum(c.path("maks").asDouble()));
                        }
                    }
                    String note = c.path("catatan").asString("").trim();
                    if (!note.isEmpty()) {
                        breakdown.append(" - ").append(note);
                    }
                    breakdown.append('\n');
                }
            }
            return new AiGradeResult(score, confidence, breakdown.toString().trim(), feedback);
        } catch (DomainValidationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DomainValidationException("Jawaban AI tidak dapat dibaca: " + ex.getMessage());
        }
    }

    public static List<SuggestionProposal> parseSuggestions(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new DomainValidationException("AI tidak memberikan jawaban.");
        }
        String cleaned = stripFences(raw);
        int start = cleaned.indexOf('[');
        int end = cleaned.lastIndexOf(']');
        if (start < 0 || end < start) {
            throw new DomainValidationException("Jawaban AI tidak berformat JSON array.");
        }
        try {
            JsonNode array = MAPPER.readTree(cleaned.substring(start, end + 1));
            if (!array.isArray()) {
                throw new DomainValidationException("Jawaban AI tidak berformat JSON array.");
            }
            List<SuggestionProposal> results = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (JsonNode node : array) {
                if (!node.isObject()) {
                    continue;
                }
                String title = truncate(node.path("judul").asString(""), MAX_TITLE);
                SuggestionKind kind = SuggestionKind.fromText(node.path("jenis").asString("")).orElse(null);
                if (title.isEmpty() || kind == null) {
                    continue;
                }
                if (!seen.add(title.toLowerCase(Locale.ROOT))) {
                    continue;
                }
                String keywords = truncate(node.path("kataKunci").asString(""), MAX_KEYWORDS);
                boolean isExercise = kind == SuggestionKind.LATIHAN;
                results.add(new SuggestionProposal(
                        title,
                        kind,
                        truncate(node.path("topik").asString(""), MAX_TOPIC),
                        keywords.isEmpty() ? title : keywords,
                        truncate(node.path("alasan").asString(""), MAX_REASON),
                        isExercise ? numberedList(node.path("soal")) : "",
                        isExercise ? numberedList(node.path("kunci")) : ""
                ));
                if (results.size() == MAX_ITEMS) {
                    break;
                }
            }
            if (results.isEmpty()) {
                throw new DomainValidationException("AI tidak memberikan saran yang valid. Coba lagi.");
            }
            return results;
        } catch (DomainValidationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DomainValidationException("Jawaban AI tidak dapat dibaca: " + ex.getMessage());
        }
    }

    static String numberedList(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        if (node.isArray()) {
            int n = 1;
            for (JsonNode item : node) {
                String text = item.asString("").replaceAll("[ \\t]+", " ").trim();
                if (!text.isEmpty()) {
                    sb.append(n++).append(". ").append(text).append('\n');
                }
            }
        } else if (node.isString()) {
            sb.append(node.asString("").replaceAll("[ \\t]+", " ").trim());
        }
        String result = sb.toString().trim();
        return result.length() <= MAX_EXERCISE ? result : result.substring(0, MAX_EXERCISE - 1).trim() + "\u2026";
    }

    private static String stripFences(String raw) {
        return raw.replaceAll("(?s)```[a-zA-Z]*", "").replace("```", "");
    }

    private static String truncate(String raw, int max) {
        if (raw == null) {
            return "";
        }
        String cleaned = raw.replaceAll("\\s+", " ").trim();
        return cleaned.length() <= max ? cleaned : cleaned.substring(0, max - 1).trim() + "\u2026";
    }

    private static String formatNum(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.US, "%.1f", v);
    }
}
