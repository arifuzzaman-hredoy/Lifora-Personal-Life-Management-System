package com.lifora.api.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifora.api.config.LiforaProperties;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the runtime wiring of Web Push: the VAPID key pair must produce a working PushService
 * (this needs BouncyCastle on the runtime classpath, which unit tests with empty keys do not touch).
 */
class WebPushServiceTest {

    @Test
    void initialisesWhenValidVapidKeysAreConfigured() throws Exception {
        KeyPair kp = keyPair();
        String pubKey = publicKey(kp);
        String privKey = privateKey(kp);

        LiforaProperties props = new LiforaProperties();
        props.getVapid().setPublicKey(pubKey);
        props.getVapid().setPrivateKey(privKey);
        props.getVapid().setSubject("mailto:test@example.com");

        WebPushService service = new WebPushService(props, new ObjectMapper());
        service.init();

        assertTrue(service.isConfigured());
        assertEquals(pubKey, service.getPublicKey());
    }

    @Test
    void servesThePublicKeyThatBelongsToThePrivateKey() throws Exception {
        KeyPair signing = keyPair();
        KeyPair unrelated = keyPair();

        LiforaProperties props = new LiforaProperties();
        // A mismatched public key makes browser push services reject every delivery with HTTP 403.
        props.getVapid().setPublicKey(publicKey(unrelated));
        props.getVapid().setPrivateKey(privateKey(signing));

        WebPushService service = new WebPushService(props, new ObjectMapper());
        service.init();

        assertTrue(service.isConfigured());
        assertEquals(publicKey(signing), service.getPublicKey());
    }

    @Test
    void staysDisabledWithoutKeys() {
        WebPushService service = new WebPushService(new LiforaProperties(), new ObjectMapper());
        service.init();
        assertFalse(service.isConfigured());
        assertNull(service.getPublicKey());
    }

    @Test
    void staysDisabledWhenThePrivateKeyIsInvalid() {
        LiforaProperties props = new LiforaProperties();
        props.getVapid().setPublicKey("BPublicKey");
        props.getVapid().setPrivateKey("not-a-valid-key!!");
        WebPushService service = new WebPushService(props, new ObjectMapper());
        service.init();
        assertFalse(service.isConfigured());
        assertNull(service.getPublicKey());
    }

    private static KeyPair keyPair() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(new ECGenParameterSpec("secp256r1"));
        return gen.generateKeyPair();
    }

    private static String publicKey(KeyPair kp) {
        ECPublicKey pub = (ECPublicKey) kp.getPublic();
        byte[] uncompressed = new byte[65];
        uncompressed[0] = 0x04;
        System.arraycopy(to32(pub.getW().getAffineX().toByteArray()), 0, uncompressed, 1, 32);
        System.arraycopy(to32(pub.getW().getAffineY().toByteArray()), 0, uncompressed, 33, 32);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(uncompressed);
    }

    private static String privateKey(KeyPair kp) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(to32(((ECPrivateKey) kp.getPrivate()).getS().toByteArray()));
    }

    private static byte[] to32(byte[] value) {
        byte[] out = new byte[32];
        if (value.length > 32) {
            System.arraycopy(value, value.length - 32, out, 0, 32);
        } else {
            System.arraycopy(value, 0, out, 32 - value.length, value.length);
        }
        return out;
    }
}
