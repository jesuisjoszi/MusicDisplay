package com.joszza.spotify.ui;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * HUD layout variants on top of S/M/L scale — inspired by compact card / pill overlays.
 */
public enum SpotifyHudStyle {
    /** Default: cover + title + artist + progress. */
    CARD,
    /** Compact strip: smaller cover, single title line (track — artist), thin progress. */
    PILL,
    /** Art-forward: larger cover, title only, progress kept. */
    COVER;

    @Nonnull
    public static SpotifyHudStyle fromString(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return CARD;
        }
        try {
            return valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return CARD;
        }
    }
}
