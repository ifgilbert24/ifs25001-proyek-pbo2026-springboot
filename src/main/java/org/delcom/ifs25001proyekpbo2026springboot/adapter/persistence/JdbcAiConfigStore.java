package org.delcom.ifs25001proyekpbo2026springboot.adapter.persistence;

import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AiConfigStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class JdbcAiConfigStore implements AiConfigStore {
    private static final Logger LOG = LoggerFactory.getLogger(JdbcAiConfigStore.class);
    private static final String KEY_ENDPOINT = "ai.endpoint";
    private static final String KEY_API_KEY = "ai.key";
    private static final String KEY_MODEL = "ai.model";
    private static final String KEY_VISION = "ai.vision";
    private static final String CIPHER_PREFIX = "v1:";
    private static final String CIPHER_ALGO = "AES/GCM/NoPadding";
    private static final String HMAC_ALGO = "HmacSHA256";
    private static final String KEY_DERIVATION_CONTEXT = "sati-ai-config-v1";
    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private final JdbcClient jdbc;
    private final SecretKey encryptionKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public JdbcAiConfigStore(
            JdbcClient jdbc,
            @Value("${sati.app-secret-key:${sati.remember-me-key:}}") String secret
    ) {
        this.jdbc = jdbc;
        this.encryptionKey = deriveKey(secret);
    }

    @Override
    public Optional<StoredAiConfig> load() {
        List<Map.Entry<String, String>> rows = jdbc.sql("""
                        SELECT setting_key, setting_value FROM app_settings
                        WHERE setting_key IN ('ai.endpoint', 'ai.key', 'ai.model', 'ai.vision')
                        """)
                .query((rs, rowNum) -> Map.entry(rs.getString("setting_key"), rs.getString("setting_value")))
                .list();
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Map<String, String> values = new HashMap<>();
        for (Map.Entry<String, String> row : rows) {
            values.put(row.getKey(), row.getValue());
        }
        String endpoint = values.getOrDefault(KEY_ENDPOINT, "").trim();
        String encryptedKey = values.getOrDefault(KEY_API_KEY, "").trim();
        if (endpoint.isEmpty() || encryptedKey.isEmpty()) {
            return Optional.empty();
        }
        String apiKey;
        try {
            apiKey = decrypt(encryptedKey);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            LOG.warn("Gagal mendekripsi kunci AI tersimpan: {}", ex.getMessage());
            return Optional.empty();
        }
        String model = values.getOrDefault(KEY_MODEL, "").trim();
        boolean vision = Boolean.parseBoolean(values.getOrDefault(KEY_VISION, "false"));
        return Optional.of(new StoredAiConfig(endpoint, apiKey, model, vision));
    }

    @Override
    @Transactional
    public void save(StoredAiConfig config) {
        String encryptedKey = encrypt(config.apiKey());
        upsert(KEY_ENDPOINT, config.endpoint().trim());
        upsert(KEY_API_KEY, encryptedKey);
        upsert(KEY_MODEL, config.model() == null ? "" : config.model().trim());
        upsert(KEY_VISION, Boolean.toString(config.vision()));
    }

    @Override
    @Transactional
    public void clear() {
        jdbc.sql("DELETE FROM app_settings WHERE setting_key IN ('ai.endpoint', 'ai.key', 'ai.model', 'ai.vision')")
                .update();
    }

    private void upsert(String key, String value) {
        jdbc.sql("DELETE FROM app_settings WHERE setting_key = :k").param("k", key).update();
        jdbc.sql("INSERT INTO app_settings (setting_key, setting_value, updated_at) VALUES (:k, :v, CURRENT_TIMESTAMP)")
                .param("k", key)
                .param("v", value)
                .update();
    }

    private String encrypt(String plaintext) {
        try {
            byte[] iv = new byte[GCM_IV_BYTES];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(CIPHER_ALGO);
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + ciphertext.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(ciphertext, 0, combined, iv.length, ciphertext.length);
            return CIPHER_PREFIX + Base64.getEncoder().encodeToString(combined);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Gagal mengenkripsi konfigurasi AI", ex);
        }
    }

    private String decrypt(String stored) throws GeneralSecurityException {
        if (!stored.startsWith(CIPHER_PREFIX)) {
            throw new IllegalArgumentException("Format enkripsi tidak valid");
        }
        byte[] combined = Base64.getDecoder().decode(stored.substring(CIPHER_PREFIX.length()));
        if (combined.length <= GCM_IV_BYTES) {
            throw new IllegalArgumentException("Data terenkripsi terlalu pendek");
        }
        byte[] iv = new byte[GCM_IV_BYTES];
        byte[] ciphertext = new byte[combined.length - GCM_IV_BYTES];
        System.arraycopy(combined, 0, iv, 0, GCM_IV_BYTES);
        System.arraycopy(combined, GCM_IV_BYTES, ciphertext, 0, ciphertext.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, encryptionKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
        return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
    }

    private SecretKey deriveKey(String secret) {
        if (secret == null || secret.isBlank()) {
            byte[] ephemeral = new byte[32];
            secureRandom.nextBytes(ephemeral);
            return new SecretKeySpec(ephemeral, "AES");
        }
        try {
            Mac mac = Mac.getInstance(HMAC_ALGO);
            mac.init(new SecretKeySpec(secret.trim().getBytes(StandardCharsets.UTF_8), HMAC_ALGO));
            byte[] derived = mac.doFinal(KEY_DERIVATION_CONTEXT.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(derived, "AES");
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Gagal menyiapkan kunci enkripsi AI", ex);
        }
    }
}
