package org.delcom.ifs25001proyekpbo2026springboot.domain.port;

import java.util.Optional;

public interface AiConfigStore {
    record StoredAiConfig(String endpoint, String apiKey, String model, boolean vision) {
    }

    Optional<StoredAiConfig> load();

    void save(StoredAiConfig config);

    void clear();
}
