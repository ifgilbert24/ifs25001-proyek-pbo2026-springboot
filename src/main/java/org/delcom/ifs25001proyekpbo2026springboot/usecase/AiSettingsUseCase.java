package org.delcom.ifs25001proyekpbo2026springboot.usecase;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AuditLog;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AiGateway;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AuditLogRepository;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;

public class AiSettingsUseCase {
    private static final int MAX_TESTS_PER_MINUTE = 5;

    public record AiConfigSnapshot(boolean configured, String endpoint, String rawKey, String model, boolean vision) {
    }

    public record AiStatus(boolean active, String host, String model, String maskedKey, boolean vision) {
    }

    public record AiTestResult(boolean success, String message, long latencyMs) {
    }

    private final AiGateway aiGateway;
    private final AuditLogRepository auditLogRepository;
    private final Deque<Instant> testCalls = new ArrayDeque<>();

    public AiSettingsUseCase(AiGateway aiGateway, AuditLogRepository auditLogRepository) {
        this.aiGateway = Objects.requireNonNull(aiGateway);
        this.auditLogRepository = Objects.requireNonNull(auditLogRepository);
    }

    public AiStatus status(User actor, AiConfigSnapshot config) {
        UserAdminUseCase.requireAdmin(actor.role());
        String host = extractHost(config.endpoint());
        String model = (config.model() == null || config.model().isBlank()) ? "gpt-4o-mini (default)" : config.model().trim();
        String masked = maskKey(config.rawKey(), config.configured());
        return new AiStatus(config.configured(), host, model, masked, config.vision());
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
