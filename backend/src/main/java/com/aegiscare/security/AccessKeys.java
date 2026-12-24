package com.aegiscare.security;

import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.exceptions.CodeGenerationException;
import dev.samstevens.totp.secret.DefaultSecretGenerator;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.HexFormat;

import static java.nio.charset.StandardCharsets.UTF_8;

@Component
public final class AccessKeys {
    private final byte[] encryptionKey;
    private final byte[] auditKey;
    private final SecureRandom random = new SecureRandom();
    private final Clock clock;

    public AccessKeys(Environment env, Clock clock) {
        this.clock = clock;
        byte[] local = env.getRequiredProperty("aegiscare.security.jwt.secret").getBytes(UTF_8);
        encryptionKey = key(env, local, "AEGISCARE_MFA_KEY");
        auditKey = key(env, local, "AEGISCARE_AUDIT_KEY");
    }

    // The main initializer requires separate keys in both hosted profiles.
    private static byte[] key(Environment env, byte[] local, String name) {
        var configured = env.getProperty(name, "");
        if (configured.isBlank()) return mac(local, "local/" + name);
        return Base64.getDecoder().decode(configured);
    }

    public String sign(String message) {
        return HexFormat.of().formatHex(mac(auditKey, message));
    }

    private static byte[] mac(byte[] key, String message) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(message.getBytes(UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot sign record");
        }
    }

    public String randomCode(int bytes) {
        byte[] data = new byte[bytes];
        random.nextBytes(data);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }

    public String newAuthenticator() { return new DefaultSecretGenerator().generate(); }

    public String seal(String accountId, String secret) {
        try {
            byte[] iv = new byte[12];
            random.nextBytes(iv);
            var cipher = cipher(Cipher.ENCRYPT_MODE, accountId, iv);
            byte[] body = cipher.doFinal(secret.getBytes(UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + body.length)
                    .put(iv).put(body).array());
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Authenticator storage unavailable");
        }
    }

    public String open(String accountId, String encoded) {
        try {
            var packet = ByteBuffer.wrap(Base64.getDecoder().decode(encoded));
            byte[] iv = new byte[12];
            packet.get(iv);
            byte[] body = new byte[packet.remaining()];
            packet.get(body);
            return new String(cipher(Cipher.DECRYPT_MODE, accountId, iv).doFinal(body), UTF_8);
        } catch (GeneralSecurityException | RuntimeException e) {
            throw new IllegalStateException("Authenticator storage unavailable");
        }
    }

    private Cipher cipher(int mode, String id, byte[] iv) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(encryptionKey, "AES"), new GCMParameterSpec(128, iv));
        cipher.updateAAD(id.getBytes(UTF_8));
        return cipher;
    }

    // Call under a database lock on the account. The caller records the accepted step.
    public long acceptedStep(String id, String encrypted, String code, long lastStep) {
        if (code == null || !code.matches("[0-9]{6}") || encrypted == null) return -1;
        String secret = open(id, encrypted);
        long now = clock.instant().getEpochSecond() / 30;
        var generator = new DefaultCodeGenerator();
        try {
            for (long step = now - 1; step <= now + 1; step++) {
                if (step > lastStep && MessageDigest.isEqual(generator.generate(secret, step).getBytes(UTF_8),
                        code.getBytes(UTF_8))) return step;
            }
            return -1;
        } catch (CodeGenerationException e) {
            throw new IllegalStateException("Authenticator unavailable");
        }
    }
}
