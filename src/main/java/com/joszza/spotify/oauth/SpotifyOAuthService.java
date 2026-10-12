package com.joszza.spotify.oauth;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.joszza.spotify.SpotifyConstants;
import com.joszza.spotify.api.SpotifyHttpClient;
import com.joszza.spotify.api.SpotifyProfile;
import com.joszza.spotify.command.SpotifyCommand;
import com.joszza.spotify.config.SpotifySetupConfig;
import com.joszza.spotify.data.SpotifyPlayerComponent;
import com.joszza.spotify.service.SpotifyPollingService;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Spotify OAuth via browser setup page. Same-PC (loopback host) finishes on callback.
 * Remote/dedicated hosts: open the advertised setup URL, then finish with
 * {@code /musicdisplay auth <code>} after Spotify login (redirect stays 127.0.0.1).
 */
public final class SpotifyOAuthService {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final Pattern CODE_IN_URL = Pattern.compile("[?&]code=([^&]+)");
    private static final SpotifyOAuthServer SERVER = new SpotifyOAuthServer();

    private SpotifyOAuthService() {}

    public record SetupBeginResult(@Nonnull String url, boolean copiedToClipboard) {}

    public static void shutdown() {
        SERVER.shutdown();
    }

    /** Restart the embedded HTTP server (e.g. after admin changes setupPort). */
    public static boolean restartServer() {
        return SERVER.restart();
    }

    /** Soft-register setup routes on Nitrado:WebServer when that plugin is installed. */
    public static void tryHookNitrado(@Nonnull com.hypixel.hytale.server.core.plugin.JavaPlugin plugin) {
        try {
            SpotifyNitradoCompat.tryHook(plugin, SERVER);
        } catch (NoClassDefFoundError e) {
            LOGGER.atInfo().log("Nitrado:WebServer not on classpath — built-in setup HTTP only");
        }
    }

    public static void unhookNitrado(@Nonnull com.hypixel.hytale.server.core.plugin.JavaPlugin plugin) {
        try {
            SpotifyNitradoCompat.unhook(plugin);
        } catch (NoClassDefFoundError ignored) {
            // soft-dep absent
        }
    }

    /**
     * Starts the browser setup page using configured setupHost/setupPort.
     * Redirect URI remains {@link SpotifyConstants#REDIRECT_URI}.
     */
    @Nullable
    public static SetupBeginResult beginSetup(@Nonnull PlayerRef playerRef, @Nonnull UUIDComponent uuidComponent) {
        boolean localOk = SERVER.ensureRunning();
        boolean nitradoOk = false;
        try {
            nitradoOk = SpotifyNitradoCompat.isHooked();
        } catch (NoClassDefFoundError ignored) {
            nitradoOk = false;
        }
        if (!localOk && !nitradoOk) {
            int port = configuredPort();
            playerRef.sendMessage(
                Message.translation("spotify.spotify.oauth.serverFailed").param("port", String.valueOf(port))
            );
            return null;
        }

        SpotifyOAuthSession session = SERVER.createSession(uuidComponent.getUuid());
        String host = configuredHost();
        int port = configuredPort();
        String url = setupUrl(host, port, session.getSessionId());
        boolean copied = SpotifySetupClipboard.tryCopy(url);
        if (!SpotifySetupConfig.isLoopbackHost(host)) {
            playerRef.sendMessage(Message.translation("spotify.spotify.oauth.remoteAuthHint"));
            if (nitradoOk) {
                playerRef.sendMessage(Message.translation("spotify.spotify.oauth.nitradoHint"));
            }
        }
        return new SetupBeginResult(url, copied);
    }

    @Nonnull
    private static String configuredHost() {
        SpotifySetupConfig config = SpotifySetupConfig.get();
        return config != null ? config.advertisedHost() : SpotifyConstants.SETUP_HOST;
    }

    private static int configuredPort() {
        SpotifySetupConfig config = SpotifySetupConfig.get();
        return config != null ? config.setupPort() : SpotifyConstants.SETUP_PORT;
    }

    /**
     * No HTTP needed: store Client ID/Secret on a session and return the Spotify authorize URL.
     * Player opens it in a browser, then finishes with {@code /musicdisplay auth <code>}.
     */
    @Nullable
    public static SetupBeginResult beginManualLogin(
        @Nonnull PlayerRef playerRef,
        @Nonnull UUIDComponent uuidComponent,
        @Nonnull String clientIdRaw,
        @Nonnull String clientSecretRaw
    ) {
        String clientId = clientIdRaw.trim();
        String clientSecret = clientSecretRaw.trim();
        if (clientId.isEmpty() || clientSecret.isEmpty()) {
            playerRef.sendMessage(Message.translation("spotify.spotify.oauth.credentialsRequired"));
            return null;
        }

        // Session store does not need the HTTP listener.
        SpotifyOAuthSession session = SERVER.createSession(uuidComponent.getUuid());
        session.setClientCredentials(clientId, clientSecret);
        String authorizeUrl = prepareAuthorizeUrl(session);
        boolean copied = SpotifySetupClipboard.tryCopy(authorizeUrl);
        playerRef.sendMessage(Message.translation("spotify.spotify.oauth.authorizeHint"));
        playerRef.sendMessage(
            Message.translation("spotify.spotify.oauth.dashboardHint")
                .param("redirect", SpotifyConstants.REDIRECT_URI)
        );
        return new SetupBeginResult(authorizeUrl, copied);
    }

    /**
     * Fallback when callback cannot reach the host: paste auth code from the browser address bar.
     */
    public static boolean completeWithCode(
        @Nonnull PlayerRef playerRef,
        @Nonnull UUIDComponent uuidComponent,
        @Nonnull String codeOrUrlRaw
    ) {
        String code = extractAuthCode(codeOrUrlRaw);
        if (code == null || code.isBlank()) {
            playerRef.sendMessage(Message.translation("spotify.spotify.oauth.codeMissing"));
            return false;
        }

        SpotifyOAuthSession session = SERVER.getSessionByPlayer(uuidComponent.getUuid());
        if (session == null || session.getClientId() == null || session.getClientSecret() == null) {
            playerRef.sendMessage(Message.translation("spotify.spotify.oauth.sessionMissing"));
            return false;
        }
        if (session.getCodeVerifier() == null || session.getCodeVerifier().isBlank()) {
            playerRef.sendMessage(Message.translation("spotify.spotify.oauth.sessionMissing"));
            return false;
        }

        LOGGER.atInfo().log(
            "Spotify token exchange codeLen=%s verifierLen=%s",
            code.length(),
            session.getCodeVerifier().length()
        );

        JsonObject json = exchangeAuthorizationCode(
            session.getClientId(),
            session.getClientSecret(),
            code,
            session.getCodeVerifier()
        );
        if (json == null) {
            playerRef.sendMessage(Message.translation("spotify.spotify.oauth.tokenExchangeFailed"));
            return false;
        }
        if (json.has("error")) {
            String spotifyError = json.get("error").getAsString();
            String spotifyDesc = json.has("error_description") ? json.get("error_description").getAsString() : "";
            playerRef.sendMessage(
                Message.translation("spotify.spotify.oauth.tokenError")
                    .param("error", spotifyError + " " + spotifyDesc)
            );
            playerRef.sendMessage(Message.translation("spotify.spotify.oauth.freshCodeHint"));
            return false;
        }
        if (!json.has("refresh_token") || !json.has("access_token")) {
            String spotifyError = json.has("error") ? json.get("error").getAsString() : "unknown";
            String spotifyDesc = json.has("error_description") ? json.get("error_description").getAsString() : "";
            playerRef.sendMessage(
                Message.translation("spotify.spotify.oauth.tokenError")
                    .param("error", spotifyError + " " + spotifyDesc)
            );
            return false;
        }

        String refreshToken = json.get("refresh_token").getAsString();
        String accessToken = json.get("access_token").getAsString();
        String grantedScopes = json.has("scope") ? json.get("scope").getAsString() : SpotifyConstants.SPOTIFY_SCOPES;
        long expiresIn = json.has("expires_in") ? json.get("expires_in").getAsLong() : 3600L;
        long expiresAt = System.currentTimeMillis() + expiresIn * 1000L;

        applyCredentialsToPlayer(
            session.getPlayerUuid(),
            session.getClientId(),
            session.getClientSecret(),
            refreshToken,
            accessToken,
            expiresAt,
            grantedScopes
        );
        SERVER.removeSession(session.getSessionId());
        return true;
    }

    /** Creates PKCE verifier on the session and returns the Spotify authorize URL. */
    @Nonnull
    static String prepareAuthorizeUrl(@Nonnull SpotifyOAuthSession session) {
        if (session.getClientId() == null) {
            throw new IllegalStateException("OAuth session missing client id");
        }
        String verifier = SpotifyPkce.createVerifier();
        session.setCodeVerifier(verifier);
        String challenge = SpotifyPkce.challengeS256(verifier);
        return buildAuthorizeUrl(session.getClientId(), session.getSessionId(), challenge);
    }

    @Nonnull
    static String buildAuthorizeUrl(
        @Nonnull String clientId,
        @Nonnull String sessionId,
        @Nonnull String codeChallenge
    ) {
        return "https://accounts.spotify.com/authorize"
            + "?client_id=" + URLEncoder.encode(clientId, StandardCharsets.UTF_8)
            + "&response_type=code"
            + "&redirect_uri=" + URLEncoder.encode(SpotifyConstants.REDIRECT_URI, StandardCharsets.UTF_8)
            + "&scope=" + URLEncoder.encode(SpotifyConstants.SPOTIFY_SCOPES, StandardCharsets.UTF_8)
            + "&show_dialog=true"
            + "&code_challenge_method=S256"
            + "&code_challenge=" + URLEncoder.encode(codeChallenge, StandardCharsets.UTF_8)
            + "&state=" + URLEncoder.encode(sessionId, StandardCharsets.UTF_8);
    }

    @Nullable
    static JsonObject exchangeAuthorizationCode(
        @Nonnull String clientId,
        @Nonnull String clientSecret,
        @Nonnull String code,
        @Nonnull String codeVerifier
    ) {
        // Match Minecraft musicdisplay: do not encode the code itself (safe alphabet).
        String tokenBody =
            "grant_type=authorization_code"
                + "&code=" + code
                + "&redirect_uri=" + URLEncoder.encode(SpotifyConstants.REDIRECT_URI, StandardCharsets.UTF_8)
                + "&client_id=" + URLEncoder.encode(clientId, StandardCharsets.UTF_8)
                + "&code_verifier=" + URLEncoder.encode(codeVerifier, StandardCharsets.UTF_8);

        String tokenResponse = SpotifyHttpClient.postForm(
            "https://accounts.spotify.com/api/token",
            Map.of(
                "Authorization", SpotifyHttpClient.basicAuth(clientId, clientSecret),
                "Content-Type", "application/x-www-form-urlencoded"
            ),
            tokenBody,
            true
        );
        if (tokenResponse == null || tokenResponse.isBlank()) {
            return null;
        }
        try {
            return JsonParser.parseString(tokenResponse).getAsJsonObject();
        } catch (Throwable t) {
            LOGGER.atWarning().withCause(t).log("Failed parsing Spotify token response");
            return null;
        }
    }

    static void applyCredentialsToPlayer(
        @Nonnull UUID playerUuid,
        @Nonnull String clientId,
        @Nonnull String clientSecret,
        @Nonnull String refreshToken,
        @Nonnull String accessToken,
        long accessTokenExpiresAt,
        @Nullable String grantedScopes
    ) {
        PlayerRef playerRef = Universe.get().getPlayer(playerUuid);
        if (playerRef == null) {
            LOGGER.atWarning().log("Spotify OAuth completed but player %s is offline", playerUuid);
            return;
        }
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) {
            return;
        }
        Store<EntityStore> store = ref.getStore();
        World world = store.getExternalData().getWorld();
        world.execute(() -> {
            if (!ref.isValid()) {
                return;
            }
            SpotifyCommand.ensureComponent(store, ref);
            SpotifyPlayerComponent state = store.getComponent(ref, SpotifyPlayerComponent.getComponentType());
            if (state == null) {
                return;
            }
            state.setCredentials(clientId, clientSecret, refreshToken);
            state.setAccessToken(accessToken, accessTokenExpiresAt);
            state.setGrantedScopes(grantedScopes);
            state.setHudEnabled(true);
            SpotifyPollingService.refreshPlayerNow(ref, store);
            playerRef.sendMessage(Message.translation("spotify.spotify.ui.setup.saved"));
            if (!state.hasPlaybackScope()) {
                playerRef.sendMessage(Message.translation("spotify.spotify.command.missingScope"));
            } else if (!SpotifyProfile.isPremium(state)) {
                playerRef.sendMessage(Message.translation("spotify.spotify.command.premiumRequired"));
            }
        });
    }

    @Nullable
    static String extractAuthCode(@Nonnull String raw) {
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        Matcher matcher = CODE_IN_URL.matcher(trimmed);
        if (matcher.find()) {
            return java.net.URLDecoder.decode(matcher.group(1), StandardCharsets.UTF_8);
        }
        if (!trimmed.contains("://") && !trimmed.contains(" ") && trimmed.length() > 20) {
            return trimmed;
        }
        return null;
    }

    @Nonnull
    private static String setupUrl(@Nonnull String host, int port, @Nonnull String sessionId) {
        String pathPrefix = "";
        try {
            if (SpotifyNitradoCompat.isHooked() && !SpotifySetupConfig.isLoopbackHost(host)) {
                pathPrefix = SpotifyNitradoCompat.pathPrefix();
            }
        } catch (NoClassDefFoundError ignored) {
            pathPrefix = "";
        }
        return "http://" + host + ":" + port
            + pathPrefix
            + SpotifyConstants.SETUP_PATH
            + "?session=" + sessionId;
    }
}
