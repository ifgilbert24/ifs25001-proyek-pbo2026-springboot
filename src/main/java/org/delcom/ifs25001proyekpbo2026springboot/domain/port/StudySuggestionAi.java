package org.delcom.ifs25001proyekpbo2026springboot.domain.port;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.LearningContext;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SuggestionProposal;

import java.util.List;

public interface StudySuggestionAi {
    boolean tersedia();

    String pesanKonfigurasi();

    List<SuggestionProposal> sarankan(LearningContext context);
}
