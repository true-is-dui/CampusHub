package com.campushub.user.session;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

public record RefreshCredential(String sessionId, String secret) {
    private static final SecureRandom RANDOM = new SecureRandom();

    public static RefreshCredential create() {
        return next(UUID.randomUUID().toString());
    }

    public static RefreshCredential next(String sessionId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return new RefreshCredential(sessionId, Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
    }

    public static RefreshCredential parse(String token) {
        if (token == null || !token.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.[A-Za-z0-9_-]{43}")) {
            return null;
        }
        return new RefreshCredential(token.substring(0, 36), token.substring(37));
    }

    public String value() {
        return sessionId + "." + secret;
    }

    public String hash() {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(secret.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
