package org.delcom.ifs25001proyekpbo2026springboot.domain.port;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StudySuggestion;

import java.util.List;
import java.util.Optional;

public interface StudySuggestionRepository {
    StudySuggestion save(StudySuggestion suggestion);

    List<StudySuggestion> findByStudentAndCourse(Long studentUserId, Long courseId);

    Optional<StudySuggestion> findById(Long id);

    void deleteById(Long id);
}
