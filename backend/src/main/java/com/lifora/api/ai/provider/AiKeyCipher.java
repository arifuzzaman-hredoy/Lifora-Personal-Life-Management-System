package com.lifora.api.ai.provider;

import com.lifora.api.config.LiforaProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM encryption for provider API keys. The master key comes from
 * {@code LIFORA_AI_ENCRYPTION_KEY} (32 base64 bytes). When that variable is not set, a dedicated
 * sub-key is derived from the server's JWT secret with HKDF-SHA256 so keys are never stored in
 * plaintext; both values are server-side environment variables and never reach the frontend.
 */
@Component
public class AiKeyCipher {
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final byte[] HKDF_SALT = "lifora-ai-provider-keys".getBytes(StandardCharsets.UTF_8);
    private static final byte[] HKDF_INFO = "aes-256-gcm".getBytes(StandardCharsets.UTF_8);

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public AiKeyCipher(LiforaProperties properties) {
        String configured = properties.getAi().getEncryptionKey();
        byte[] keyBytes;
        if (configured != null && !configured.isBlank()) {
            keyBytes = Base64.getDecoder().decode(configured.trim());
            if (keyBytes.length != 32) {
                throw new IllegalStateException("LIFORA_AI_ENCRYPTION_KEY must be 32 bytes encoded as base64");
            }
        } else {
            String jwtSecret = properties.getJwtSecret();
            if (jwtSecret == null || jwtSecret.trim().length() < 32) {
                throw new IllegalStateException("Set LIFORA_AI_ENCRYPTION_KEY or a strong LIFORA_JWT_SECRET to encrypt AI provider keys");
            }
            keyBytes = hkdf(jwtSecret.getBytes(StandardCharsets.UTF_8));
        }
        this.key = new SecretKeySpec(keyBytes, "AES");
    }

    public String encrypt(String plaintext) {
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[iv.length + ciphertext.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(ciphertext, 0, out, iv.length, ciphertext.length);
            return Base64.getEncoder().encodeToString(out);
        } catch (Exception e) {
            throw new IllegalStateException("Could not encrypt the provider key");
        }
    }

    public String decrypt(String stored) {
        try {
            byte[] raw = Base64.getDecoder().decode(stored);
            byte[] iv = new byte[IV_BYTES];
            System.arraycopy(raw, 0, iv, 0, IV_BYTES);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] plaintext = cipher.doFinal(raw, IV_BYTES, raw.length - IV_BYTES);
            return new String(plaintext, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Could not decrypt the provider key");
        }
    }

    /** Masked display value, e.g. sk-...4f2a. The plaintext is never returned by the API. */
    public static String mask(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) return null;
        String trimmed = apiKey.trim();
        if (trimmed.length() <= 8) return "…";
        String tail = trimmed.substring(trimmed.length() - 4);
        String head = trimmed.substring(0, 3);
        String masked = head + "…" + tail;
        return masked.length() > 40 ? masked.substring(0, 40) : masked;
    }

    private static byte[] hkdf(byte[] ikm) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(HKDF_SALT, "HmacSHA256"));
            byte[] prk = mac.doFinal(ikm);
            mac.init(new SecretKeySpec(prk, "HmacSHA256"));
            mac.update(HKDF_INFO);
            mac.update((byte) 1);
            return mac.doFinal();
        } catch (Exception e) {
            throw new IllegalStateException("Could not derive the AI key encryption key");
        }
    }
}
