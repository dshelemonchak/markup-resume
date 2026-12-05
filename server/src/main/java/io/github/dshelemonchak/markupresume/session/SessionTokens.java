package io.github.dshelemonchak.markupresume.session;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Pattern;

/** The session token as the cookie carries it: 32 random bytes in base64url, stored only as its hash (ADR-0027). */
public final class SessionTokens {

    private static final Pattern TOKEN_FORMAT = Pattern.compile("[A-Za-z0-9_-]{43}");
    /** 256 random bits: guessing a token is out of reach, however many requests an attacker sends. */
    private static final int TOKEN_BYTES = 32;

    private static final SecureRandom RANDOM = new SecureRandom();

    private SessionTokens() {}

    /** A new token for the cookie; only its {@link #hash} is stored. */
    public static String newToken() {
        byte[] token = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(token);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(token);
    }

    /** The stored hash for a token from a cookie; empty when the value is not a token at all. */
    public static Optional<byte[]> hash(String token) {
        if (!TOKEN_FORMAT.matcher(token).matches()) {
            return Optional.empty();
        }
        return Optional.of(sha256(Base64.getUrlDecoder().decode(token.getBytes(StandardCharsets.US_ASCII))));
    }

    private static byte[] sha256(byte[] bytes) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(bytes);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is missing from this JVM", impossible);
        }
    }
}
