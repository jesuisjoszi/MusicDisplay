package com.joszza.spotify.ui;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * One-tap HUD color presets (CustomUI text colors). Custom hex overrides still win when set.
 */
public enum SpotifyHudTheme {
    SPOTIFY("#e8eaed", "#1db954", "#6b7280"),
    MIDNIGHT("#e2e8f0", "#94a3b8", "#64748b"),
    NEON("#f5d0fe", "#22d3ee", "#a78bfa"),
    EMBER("#ffedd5", "#fb923c", "#a8a29e"),
    FROST("#e0f2fe", "#38bdf8", "#64748b");

    @Nonnull
    private final String trackColor;
    @Nonnull
    private final String artistColor;
    @Nonnull
    private final String timeColor;

    SpotifyHudTheme(
        @Nonnull String trackColor,
        @Nonnull String artistColor,
        @Nonnull String timeColor
    ) {
        this.trackColor = trackColor;
        this.artistColor = artistColor;
        this.timeColor = timeColor;
    }

    @Nonnull
    public String getTrackColor() {
        return trackColor;
    }

    @Nonnull
    public String getArtistColor() {
        return artistColor;
    }

    @Nonnull
    public String getTimeColor() {
        return timeColor;
    }

    @Nonnull
    public static SpotifyHudTheme fromString(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return SPOTIFY;
        }
        try {
            return valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return SPOTIFY;
        }
    }
}
