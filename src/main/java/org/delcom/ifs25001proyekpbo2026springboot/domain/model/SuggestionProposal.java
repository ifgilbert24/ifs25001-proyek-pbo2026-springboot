package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

import java.io.Serial;
import java.io.Serializable;

public record SuggestionProposal(
        String title,
        SuggestionKind kind,
        String topic,
        String keywords,
        String reason,
        String exercise,
        String answerKey
) implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
}
