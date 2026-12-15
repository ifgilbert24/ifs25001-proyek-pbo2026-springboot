package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

public record AiGradeResult(
        double score,
        String confidence,
        String breakdown,
        String feedback
) {
    public AiGradeResult {
        score = Math.round(Math.max(0.0, Math.min(100.0, score)) * 10.0) / 10.0;
        confidence = confidence == null || confidence.isBlank() ? "sedang" : confidence.trim();
        breakdown = breakdown == null ? "" : breakdown.trim();
        feedback = feedback == null ? "" : feedback.trim();
    }
}
