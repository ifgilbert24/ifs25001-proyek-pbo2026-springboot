package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

public record AiAnswer(
        String question,
        String answer,
        String basis,
        boolean aiGenerated,
        boolean blockedIntegrity
) {
}
