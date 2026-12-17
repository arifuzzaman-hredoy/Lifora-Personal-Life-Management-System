package com.lifora.api.ai.provider;

import com.lifora.api.config.LiforaProperties;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class AiKeyCipherTest {

    private AiKeyCipher cipher() {
        LiforaProperties properties = new LiforaProperties();
        properties.getAi().setEncryptionKey(Base64.getEncoder().encodeToString(new byte[32]));
        return new AiKeyCipher(properties);
    }

    @Test
    void encryptsWithAesGcmAndRoundTrips() {
        AiKeyCipher cipher = cipher();
        String secret = "test-key-abcdef-1234567890";
        String first = cipher.encrypt(secret);
        String second = cipher.encrypt(secret);
        assertNotEquals(secret, first);
        assertNotEquals(first, second, "a random IV must make every ciphertext unique");
        assertEquals(secret, cipher.decrypt(first));
        assertEquals(secret, cipher.decrypt(second));
    }

    @Test
    void tamperedCiphertextIsRejected() {
        AiKeyCipher cipher = cipher();
        String encrypted = cipher.encrypt("test-key-abcdef");
        byte[] raw = Base64.getDecoder().decode(encrypted);
        raw[raw.length - 1] ^= 0x01;
        String tampered = Base64.getEncoder().encodeToString(raw);
        assertThrows(IllegalStateException.class, () -> cipher.decrypt(tampered));
    }

    @Test
    void aDifferentMasterKeyCannotDecrypt() {
        String encrypted = cipher().encrypt("test-key-abcdef");
        LiforaProperties other = new LiforaProperties();
        other.getAi().setEncryptionKey(Base64.getEncoder().encodeToString(java.util.Arrays.copyOf(new byte[] { 1 }, 32)));
        assertThrows(IllegalStateException.class, () -> new AiKeyCipher(other).decrypt(encrypted));
    }

    @Test
    void masksKeysWithoutRevealingTheMiddle() {
        assertEquals("tes…3210", AiKeyCipher.mask("test-key-3210"));
        assertEquals("…", AiKeyCipher.mask("abc"));
        assertNull(AiKeyCipher.mask(""));
    }
}
