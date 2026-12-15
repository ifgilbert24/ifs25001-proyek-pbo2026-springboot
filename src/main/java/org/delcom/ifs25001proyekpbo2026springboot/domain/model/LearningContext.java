package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

import java.util.List;

public record LearningContext(
        String courseCode,
        String courseName,
        int semester,
        List<String> materials,
        List<String> assignments,
        Double finalScore,
        List<String> alreadySavedTitles,
        int requestedCount,
        String focusTitle,
        String focusContent,
        String focusFileName,
        String focusFileKey,
        SuggestionKind onlyKind
) {
    public boolean hasFocus() {
        return focusTitle != null && !focusTitle.isBlank();
    }
}
