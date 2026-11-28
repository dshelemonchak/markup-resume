package io.github.dshelemonchak.markupresume.app.signin;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Pattern;

/** The session token as the cookie carries it: 32 random bytes in base64url, stored only as its hash (ADR-0027). */
public final class SessionTokens {

    private static final Pattern TOKEN_FORMAT = Pattern.compile("[A-Za-z0-9_-]{43}");

    private SessionTokens() {}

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
