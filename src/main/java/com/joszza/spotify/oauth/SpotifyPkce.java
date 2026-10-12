package com.joszza.spotify.oauth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.annotation.Nonnull;

/** PKCE (S256) helpers for Spotify Authorization Code flow. */
final class SpotifyPkce {
    private static final SecureRandom RANDOM = new SecureRandom();

    private SpotifyPkce() {}

    @Nonnull
    static String createVerifier() {
        byte[] bytes = new byte[64];
        RANDOM.nextBytes(bytes);
        return base64Url(bytes);
    }

    @Nonnull
    static String challengeS256(@Nonnull String verifier) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return base64Url(hash);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    @Nonnull
    private static String base64Url(@Nonnull byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
