package com.joszza.spotify.api;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.joszza.spotify.data.SpotifyPlayerComponent;
import java.util.Map;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public final class SpotifyProfile {
    private static final String ME_API = "https://api.spotify.com/v1/me";
    private static final long CACHE_TTL_MS = 30L * 60L * 1000L;

    private SpotifyProfile() {}

    @Nullable
    public static String fetchProduct(@Nonnull SpotifyPlayerComponent state) {
        String cached = state.getCachedSpotifyProduct();
        long fetchedAt = state.getCachedSpotifyProductAt();
        if (cached != null && fetchedAt > 0L && System.currentTimeMillis() - fetchedAt < CACHE_TTL_MS) {
            return cached;
        }

        String token = SpotifyAuth.ensureAccessToken(state);
        if (token == null) {
            return cached;
        }
        SpotifyHttpClient.HttpResult result = SpotifyHttpClient.get(
            ME_API,
            Map.of("Authorization", "Bearer " + token)
        );
        if (result.code() == 401) {
            state.clearAccessToken();
            token = SpotifyAuth.ensureAccessToken(state);
            if (token == null) {
                return cached;
            }
            result = SpotifyHttpClient.get(ME_API, Map.of("Authorization", "Bearer " + token));
        }
        if (!result.ok() || result.body().isBlank()) {
            // Keep last known product so a transient 403 on /me does not block Premium controls.
            return cached;
        }
        try {
            JsonObject root = JsonParser.parseString(result.body()).getAsJsonObject();
            String product = root.has("product") ? root.get("product").getAsString() : null;
            if (product != null) {
                state.setCachedSpotifyProduct(product);
            }
            return product;
        } catch (Exception e) {
            return cached;
        }
    }

    public static boolean isPremium(@Nonnull SpotifyPlayerComponent state) {
        String product = fetchProduct(state);
        if (product == null) {
            // Unknown — do not hard-block; let the playback API return a real 403 if needed.
            return true;
        }
        return "premium".equalsIgnoreCase(product);
    }

    public static void clearCache(@Nonnull SpotifyPlayerComponent state) {
        state.setCachedSpotifyProduct(null);
    }
}
