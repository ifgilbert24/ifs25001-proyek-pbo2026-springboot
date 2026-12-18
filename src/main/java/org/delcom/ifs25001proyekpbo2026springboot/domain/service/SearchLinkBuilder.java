package org.delcom.ifs25001proyekpbo2026springboot.domain.service;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SuggestionKind;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public final class SearchLinkBuilder {
    private SearchLinkBuilder() {
    }

    public static String buildUrl(SuggestionKind kind, String keywords, String fallbackTitle) {
        String raw;
        if (keywords != null && !keywords.isBlank()) {
            raw = keywords;
        } else {
            raw = fallbackTitle == null ? "" : fallbackTitle;
        }
        String query = raw.trim();
        if (kind == SuggestionKind.LATIHAN && !query.toLowerCase().contains("latihan")) {
            query = query + " latihan soal";
        }
        String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8);
        if (kind == SuggestionKind.VIDEO) {
            return "https://www.youtube.com/results?search_query=" + encoded;
        }
        return "https://www.google.com/search?q=" + encoded;
    }
}
