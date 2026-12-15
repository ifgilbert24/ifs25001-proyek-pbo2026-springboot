package org.delcom.ifs25001proyekpbo2026springboot.domain.port;

import java.util.Optional;

public interface AiGateway {
    Optional<String> complete(AiRequest request);

    default Optional<String> complete(String systemPrompt, String userPrompt) {
        return complete(new AiRequest(systemPrompt, userPrompt, 320, 0.2, 15));
    }

    record AiRequest(String systemPrompt, String userPrompt, int maxTokens, double temperature, int timeoutSeconds) {
        public AiRequest(String systemPrompt, String userPrompt, int maxTokens, double temperature) {
            this(systemPrompt, userPrompt, maxTokens, temperature, 15);
        }
    }
}
