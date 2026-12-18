package org.delcom.ifs25001proyekpbo2026springboot.usecase;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AuditLog;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AiConfigStore;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AiGateway;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AuditLogRepository;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public class AiSettingsUseCase {
    private static final int MAX_TESTS_PER_MINUTE = 5;
    private static final Set<String> PLACEHOLDER_KEYS = Set.of(
            "key", "changeme", "your-key", "your_api_key", "placeholder", "nama-key"
    );

    public record AiConfigSnapshot(boolean configured, boolean fromEnv, String endpoint, String rawKey, String model, boolean vision) {
        public AiConfigSnapshot(boolean configured, String endpoint, String rawKey, String model, boolean vision) {
            this(configured, false, endpoint, rawKey, model, vision);
        }
    }

    public record AiStatus(boolean active, String host, String model, String maskedKey, boolean vision,
                           boolean fromEnv, String endpoint, boolean hasDbConfig) {
    }

    public record AiTestResult(boolean success, String message, long latencyMs) {
    }

    private final AiGateway aiGateway;
    private final AuditLogRepository auditLogRepository;
    private final AiConfigStore aiConfigStore;
    private final Deque<Instant> testCalls = new ArrayDeque<>();

    public AiSettingsUseCase(AiGateway aiGateway, AuditLogRepository auditLogRepository) {
        this(aiGateway, auditLogRepository, new NoopAiConfigStore());
    }

    public AiSettingsUseCase(AiGateway aiGateway, AuditLogRepository auditLogRepository, AiConfigStore aiConfigStore) {
        this.aiGateway = Objects.requireNonNull(aiGateway);
        this.auditLogRepository = Objects.requireNonNull(auditLogRepository);
        this.aiConfigStore = Objects.requireNonNull(aiConfigStore);
    }

    public AiStatus status(User actor, AiConfigSnapshot config) {
        UserAdminUseCase.requireAdmin(actor.role());
        String host = extractHost(config.endpoint());
        String model = (config.model() == null || config.model().isBlank()) ? "gpt-4o-mini (default)" : config.model().trim();
        String masked = maskKey(config.rawKey(), config.configured());
        String safeEndpoint = config.endpoint() == null ? "" : config.endpoint().trim();
        boolean hasDb = aiConfigStore.load().isPresent();
        return new AiStatus(config.configured(), host, model, masked, config.vision(), config.fromEnv(), safeEndpoint, hasDb);
    }

    public AiConfigStore.StoredAiConfig saveConfig(
            User actor,
            String endpoint,
            String rawKey,
            String model,
            boolean vision,
            String existingRawKey
    ) {
        UserAdminUseCase.requireAdmin(actor.role());
        String cleanEndpoint = validateEndpoint(endpoint);
        String candidateKey = (rawKey == null || rawKey.isBlank()) ? existingRawKey : rawKey;
        if (candidateKey == null || candidateKey.isBlank()) {
            throw new DomainValidationException("Kunci API AI wajib diisi.");
        }
        String cleanKey = candidateKey.trim();
        if (PLACEHOLDER_KEYS.contains(cleanKey.toLowerCase(Locale.ROOT))) {
            throw new DomainValidationException("Gunakan kunci API AI yang valid, bukan nilai contoh.");
        }
        String cleanModel = model == null ? "" : model.trim();
        AiConfigStore.StoredAiConfig stored = new AiConfigStore.StoredAiConfig(cleanEndpoint, cleanKey, cleanModel, vision);
        aiConfigStore.save(stored);
        auditLogRepository.append(AuditLog.of(
                "AI_SETTINGS_SAVE", actor.username(), actor.role().name(),
                "AiSettings", extractHost(cleanEndpoint),
                "Konfigurasi AI disimpan terenkripsi (model: " + (cleanModel.isEmpty() ? "default" : cleanModel) + ")"
        ));
        return stored;
    }

    public void clearConfig(User actor) {
        UserAdminUseCase.requireAdmin(actor.role());
        aiConfigStore.clear();
        auditLogRepository.append(AuditLog.of(
                "AI_SETTINGS_CLEAR", actor.username(), actor.role().name(),
                "AiSettings", "clear",
                "Konfigurasi AI basis data dihapus"
        ));
    }

    private static String validateEndpoint(String endpoint) {
        if (endpoint == null || endpoint.isBlank()) {
            throw new DomainValidationException("Endpoint API AI wajib diisi.");
        }
        String trimmed = endpoint.trim();
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if ("https".equalsIgnoreCase(scheme) && host != null && !host.isBlank()) {
                return trimmed;
            }
            if ("http".equalsIgnoreCase(scheme) && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host))) {
                return trimmed;
            }
        } catch (IllegalArgumentException ignored) {
            // handled below
        }
        throw new DomainValidationException("Endpoint API AI harus berupa URL https:// yang valid (atau http://localhost).");
    }

    private static final class NoopAiConfigStore implements AiConfigStore {
        @Override
        public Optional<StoredAiConfig> load() {
            return Optional.empty();
        }

        @Override
        public void save(StoredAiConfig config) {
        }

        @Override
        public void clear() {
        }
    }

    public AiTestResult testConnection(User actor, AiConfigSnapshot config) {
        UserAdminUseCase.requireAdmin(actor.role());
        if (!config.configured()) {
            throw new DomainValidationException("Layanan AI belum dikonfigurasi pada variabel lingkungan.");
        }
        enforceTestRateLimit();

        long start = System.currentTimeMillis();
        var reply = aiGateway.complete(new AiGateway.AiRequest(
                "Balas hanya dengan kata OK.",
                "Balas OK",
                20,
                0.0,
                15
        ));
        long latency = Math.max(1L, System.currentTimeMillis() - start);
        boolean ok = reply.isPresent() && !reply.get().isBlank();
        auditLogRepository.append(AuditLog.of(
                "AI_ASK", actor.username(), actor.role().name(),
                "AiSettings", ok ? "ok" : "fail",
                "Uji koneksi AI (" + (ok ? "berhasil" : "gagal") + ", " + latency + " ms)"
        ));
        return ok
                ? new AiTestResult(true, "Koneksi AI berhasil merespons dalam " + latency + " ms.", latency)
                : new AiTestResult(false, "Koneksi AI gagal atau tidak merespons. Periksa OPENAI_ENDPOINT, OPENAI_KEY, dan OPENAI_MODEL.", latency);
    }

    private synchronized void enforceTestRateLimit() {
        Instant now = Instant.now();
        Instant cutoff = now.minusSeconds(60);
        while (!testCalls.isEmpty() && testCalls.peekFirst().isBefore(cutoff)) {
            testCalls.pollFirst();
        }
        if (testCalls.size() >= MAX_TESTS_PER_MINUTE) {
            throw new DomainValidationException("Uji koneksi dibatasi maksimal 5 kali per menit. Tunggu sebentar.");
        }
        testCalls.addLast(now);
    }

    static String extractHost(String endpoint) {
        if (endpoint == null || endpoint.isBlank()) {
            return "-";
        }
        try {
            URI uri = URI.create(endpoint.trim());
            return uri.getHost() != null ? uri.getHost() : "-";
        } catch (Exception ex) {
            return "-";
        }
    }

    static String maskKey(String rawKey, boolean configured) {
        if (!configured || rawKey == null || rawKey.isBlank()) {
            return "Belum diatur";
        }
        String trimmed = rawKey.trim();
        if (trimmed.length() <= 8) {
            return "********";
        }
        return trimmed.substring(0, 4) + "*****" + trimmed.substring(trimmed.length() - 4);
    }
}
