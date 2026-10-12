package com.joszza.spotify.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.joszza.spotify.SpotifyConstants;
import com.hypixel.hytale.logger.HytaleLogger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Persisted OAuth setup advertisement settings (host/port for Connect Spotify URLs).
 * Does not change Spotify redirect URI — that stays loopback.
 */
public final class SpotifySetupConfig {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    @Nullable
    private static volatile SpotifySetupConfig instance;

    @Nonnull
    private final Path file;
    @Nonnull
    private String setupHost = SpotifyConstants.SETUP_HOST;
    private int setupPort = SpotifyConstants.SETUP_PORT;

    public SpotifySetupConfig(@Nonnull Path dataDirectory) {
        this.file = dataDirectory.resolve(SpotifyConstants.CONFIG_FILE);
    }

    @Nullable
    public static SpotifySetupConfig get() {
        return instance;
    }

    public static void setInstance(@Nullable SpotifySetupConfig config) {
        instance = config;
    }

    @Nonnull
    public String setupHost() {
        return setupHost;
    }

    public int setupPort() {
        return setupPort;
    }

    public boolean isRemoteSetupHost() {
        return !isLoopbackHost(setupHost);
    }

    @Nonnull
    public String advertisedHost() {
        String trimmed = setupHost == null ? "" : setupHost.trim();
        return isLoopbackHost(trimmed) ? SpotifyConstants.SETUP_HOST : trimmed;
    }

    @Nonnull
    public String exampleSetupUrl() {
        String prefix = "";
        try {
            if (com.joszza.spotify.oauth.SpotifyNitradoCompat.isHooked() && isRemoteSetupHost()) {
                prefix = com.joszza.spotify.oauth.SpotifyNitradoCompat.pathPrefix();
            }
        } catch (NoClassDefFoundError ignored) {
            prefix = "";
        }
        return "http://" + advertisedHost() + ":" + setupPort + prefix + SpotifyConstants.SETUP_PATH + "?session=<id>";
    }

    public void setSetupHost(@Nonnull String host) {
        String trimmed = host.trim();
        this.setupHost = trimmed.isEmpty() ? SpotifyConstants.SETUP_HOST : trimmed;
    }

    public boolean setSetupPort(int port) {
        if (port < 1 || port > 65535) {
            return false;
        }
        this.setupPort = port;
        return true;
    }

    public void reset() {
        this.setupHost = SpotifyConstants.SETUP_HOST;
        this.setupPort = SpotifyConstants.SETUP_PORT;
    }

    public void load() {
        try {
            Files.createDirectories(file.getParent());
            if (!Files.isRegularFile(file)) {
                save();
                return;
            }
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
            if (obj.has("setupHost") && obj.get("setupHost").isJsonPrimitive()) {
                setSetupHost(obj.get("setupHost").getAsString());
            }
            if (obj.has("setupPort") && obj.get("setupPort").isJsonPrimitive()) {
                int port = obj.get("setupPort").getAsInt();
                if (!setSetupPort(port)) {
                    this.setupPort = SpotifyConstants.SETUP_PORT;
                }
            }
        } catch (Exception e) {
            LOGGER.atWarning().withCause(e).log("Could not load %s — using defaults", file);
            reset();
        }
    }

    public void save() {
        try {
            Files.createDirectories(file.getParent());
            JsonObject obj = new JsonObject();
            obj.addProperty("setupHost", setupHost);
            obj.addProperty("setupPort", setupPort);
            Files.writeString(file, GSON.toJson(obj), StandardCharsets.UTF_8);
        } catch (Exception e) {
            LOGGER.atWarning().withCause(e).log("Could not save %s", file);
        }
    }

    public static boolean isLoopbackHost(@Nullable String host) {
        if (host == null || host.isBlank()) {
            return true;
        }
        String h = host.trim().toLowerCase();
        return h.equals("127.0.0.1") || h.equals("localhost") || h.equals("::1");
    }
}
