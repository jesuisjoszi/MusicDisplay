package com.joszza.spotify.ui;

import com.joszza.spotify.data.SpotifyPlayerComponent;
import com.hypixel.hytale.server.core.ui.Anchor;
import com.hypixel.hytale.server.core.ui.Value;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import javax.annotation.Nonnull;

/**
 * Keeps HUD geometry paired across S/M/L and layout styles (Card / Pill / Cover).
 */
public final class SpotifyHudLayout {
    public static final int DEFAULT_OFFSET = 24;

    private SpotifyHudLayout() {}

    public static void applyRootAnchor(@Nonnull UICommandBuilder builder, @Nonnull SpotifyPlayerComponent state) {
        builder.setObject("#SpotifyHudRoot.Anchor", buildRootAnchor(state));
    }

    public static void applyAppearance(@Nonnull UICommandBuilder builder, @Nonnull SpotifyPlayerComponent state) {
        applyRootAnchor(builder, state);
        SpotifyHudScale scale = state.getHudScale();
        SpotifyHudStyle style = state.getHudStyle();
        boolean albumOn = state.isHudAlbumArtVisible();
        boolean showArtist = style != SpotifyHudStyle.PILL && style != SpotifyHudStyle.COVER;

        int coverSize = coverSize(scale, style, albumOn);
        int gap = style == SpotifyHudStyle.PILL ? Math.max(6, scale.getCoverGap() - 2) : scale.getCoverGap();
        int trackRow = style == SpotifyHudStyle.PILL
            ? scale.getTrackRowHeight() + 4
            : scale.getTrackRowHeight();
        int artistRow = showArtist ? scale.getArtistRowHeight() : 0;
        int rowHeight = albumOn
            ? Math.max(coverSize, trackRow + artistRow + 2)
            : trackRow + artistRow + 2;
        int progressH = style == SpotifyHudStyle.PILL
            ? Math.max(2, scale.getProgressHeight() - 1)
            : scale.getProgressHeight();
        int progressSection = style == SpotifyHudStyle.PILL
            ? Math.max(14, scale.getProgressSectionHeight() - 2)
            : scale.getProgressSectionHeight();
        int trackFont = style == SpotifyHudStyle.COVER
            ? scale.getTrackFontSize() + 1
            : scale.getTrackFontSize();

        builder.setObject("#MainRow.Anchor", heightBottom(rowHeight, scale.getMainRowBottomGap()));
        builder.set("#AlbumArtBox.Visible", albumOn);
        if (albumOn) {
            builder.setObject("#AlbumArtBox.Anchor", box(coverSize, coverSize, gap));
            builder.setObject("#AlbumArt.Anchor", size(coverSize, coverSize));
        }
        builder.setObject("#TextColumn.Anchor", heightOnly(rowHeight));
        builder.setObject("#TrackLine.Anchor", heightBottom(trackRow, showArtist ? 2 : 0));
        builder.set("#ArtistLine.Visible", showArtist);
        if (showArtist) {
            builder.setObject("#ArtistLine.Anchor", heightOnly(artistRow));
        }
        builder.setObject("#ProgressSection.Anchor", heightOnly(progressSection));
        builder.setObject("#TimeBadge.Anchor", heightBottom(Math.max(10, scale.getTimeFontSize() + 2), 2));
        builder.setObject("#TrackProgressBar.Anchor", progressAnchor(progressH));

        builder.set("#TrackLine.Style.FontSize", trackFont);
        builder.set("#ArtistLine.Style.FontSize", scale.getArtistFontSize());
        builder.set("#TimeBadge.Style.FontSize", scale.getTimeFontSize());
        builder.set("#TrackLine.Style.TextColor", SpotifyHudColors.track(state));
        builder.set("#ArtistLine.Style.TextColor", SpotifyHudColors.artist(state));
        builder.set("#TimeBadge.Style.TextColor", SpotifyHudColors.time(state));
        builder.set("#TrackLine.Style.RenderBold", true);
        builder.set("#ArtistLine.Style.RenderBold", false);
        builder.set("#TimeBadge.Style.RenderBold", false);
        builder.set("#TrackLine.Style.Wrap", false);
        builder.set("#ArtistLine.Style.Wrap", false);
        builder.set("#ProgressSection.Visible", state.isHudProgressVisible());
    }

    private static int coverSize(@Nonnull SpotifyHudScale scale, @Nonnull SpotifyHudStyle style, boolean albumOn) {
        if (!albumOn) {
            return 0;
        }
        return switch (style) {
            case PILL -> Math.max(28, (int) (scale.getCoverSize() * 0.72));
            case COVER -> Math.max(scale.getCoverSize() + 12, (int) (scale.getCoverSize() * 1.35));
            case CARD -> scale.getCoverSize();
        };
    }

    public static int panelWidth(@Nonnull SpotifyPlayerComponent state) {
        SpotifyHudScale scale = state.getHudScale();
        return switch (state.getHudStyle()) {
            case PILL -> Math.max(200, scale.getPanelWidth() - 40);
            case COVER -> scale.getPanelWidth() + 24;
            case CARD -> scale.getPanelWidth();
        };
    }

    @Nonnull
    private static Anchor box(int width, int height, int right) {
        Anchor anchor = new Anchor();
        anchor.setWidth(Value.of(width));
        anchor.setHeight(Value.of(height));
        anchor.setRight(Value.of(right));
        return anchor;
    }

    @Nonnull
    private static Anchor size(int width, int height) {
        Anchor anchor = new Anchor();
        anchor.setWidth(Value.of(width));
        anchor.setHeight(Value.of(height));
        return anchor;
    }

    @Nonnull
    private static Anchor heightOnly(int height) {
        Anchor anchor = new Anchor();
        anchor.setHeight(Value.of(height));
        return anchor;
    }

    @Nonnull
    private static Anchor heightBottom(int height, int bottom) {
        Anchor anchor = new Anchor();
        anchor.setHeight(Value.of(height));
        anchor.setBottom(Value.of(bottom));
        return anchor;
    }

    @Nonnull
    private static Anchor progressAnchor(int height) {
        Anchor anchor = new Anchor();
        anchor.setLeft(Value.of(0));
        anchor.setRight(Value.of(0));
        anchor.setHeight(Value.of(height));
        return anchor;
    }

    @Nonnull
    public static Anchor buildRootAnchor(@Nonnull SpotifyPlayerComponent state) {
        SpotifyHudPosition position = state.getHudPosition();
        int offsetX = clampOffset(state.getHudOffsetX());
        int offsetY = clampOffset(state.getHudOffsetY());

        Anchor anchor = new Anchor();
        anchor.setWidth(Value.of(panelWidth(state)));
        switch (position) {
            case BOTTOM_RIGHT -> {
                anchor.setBottom(Value.of(offsetY));
                anchor.setRight(Value.of(offsetX));
            }
            case TOP_LEFT -> {
                anchor.setTop(Value.of(offsetY));
                anchor.setLeft(Value.of(offsetX));
            }
            case TOP_RIGHT -> {
                anchor.setTop(Value.of(offsetY));
                anchor.setRight(Value.of(offsetX));
            }
            case BOTTOM_LEFT -> {
                anchor.setBottom(Value.of(offsetY));
                anchor.setLeft(Value.of(offsetX));
            }
        }
        return anchor;
    }

    private static int clampOffset(int value) {
        return Math.max(8, Math.min(200, value));
    }
}
