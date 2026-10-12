package com.joszza.spotify.oauth;

import com.hypixel.hytale.common.plugin.PluginIdentifier;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.PluginManager;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import net.nitrado.hytale.plugins.webserver.WebServerPlugin;

/**
 * Optional soft-hook into {@code Nitrado:WebServer}. Loaded only when that plugin is present;
 * callers must catch {@link NoClassDefFoundError}. Does not change Spotify redirect URI.
 */
public final class SpotifyNitradoCompat {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();

    private static volatile boolean hooked;
    @Nullable
    private static WebServerPlugin webServerPlugin;
    @Nullable
    private static String pathPrefix;

    private SpotifyNitradoCompat() {}

    public static boolean isHooked() {
        return hooked;
    }

    /** e.g. {@code /joszza/Music%20Display} — empty when not hooked. */
    @Nonnull
    public static String pathPrefix() {
        return pathPrefix != null ? pathPrefix : "";
    }

    public static void tryHook(@Nonnull JavaPlugin plugin, @Nonnull SpotifyOAuthServer oauthServer) {
        var installed = PluginManager.get().getPlugin(new PluginIdentifier("Nitrado", "WebServer"));
        if (!(installed instanceof WebServerPlugin webServer)) {
            LOGGER.atInfo().log("Nitrado:WebServer not present — using built-in setup HTTP only");
            return;
        }

        webServerPlugin = webServer;
        PluginIdentifier id = new PluginIdentifier(plugin.getManifest());
        pathPrefix = "/" + encodeSegment(id.getGroup()) + "/" + encodeSegment(id.getName());

        try {
            webServer.addServlet(plugin, "/setup", new SetupServlet(oauthServer));
            webServer.addServlet(plugin, "/submit", new SubmitServlet(oauthServer));
            // Callback stays on 127.0.0.1:8888 for Spotify Dashboard compatibility;
            // still register under Nitrado for completeness if someone points a browser there.
            webServer.addServlet(plugin, "/callback", new CallbackServlet(oauthServer));
            hooked = true;
            LOGGER.atInfo().log(
                "Registered MusicDisplay Spotify setup on Nitrado:WebServer at %s/setup (redirect URI still %s)",
                pathPrefix,
                com.joszza.spotify.SpotifyConstants.REDIRECT_URI
            );
        } catch (Exception e) {
            hooked = false;
            pathPrefix = null;
            webServerPlugin = null;
            LOGGER.atWarning().withCause(e).log("Failed to register Nitrado:WebServer routes");
        }
    }

    public static void unhook(@Nonnull JavaPlugin plugin) {
        if (webServerPlugin == null) {
            hooked = false;
            pathPrefix = null;
            return;
        }
        try {
            webServerPlugin.removeServlets(plugin);
        } catch (Exception e) {
            LOGGER.atWarning().withCause(e).log("Failed to unregister Nitrado:WebServer routes");
        }
        webServerPlugin = null;
        hooked = false;
        pathPrefix = null;
    }

    @Nonnull
    private static String encodeSegment(@Nonnull String raw) {
        return URLEncoder.encode(raw, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static void write(
        @Nonnull HttpServletResponse response,
        @Nonnull SpotifyOAuthServer.HttpResult result
    ) throws IOException {
        if (result.redirectLocation() != null) {
            response.setStatus(result.status());
            response.setHeader("Location", result.redirectLocation());
            return;
        }
        response.setStatus(result.status());
        if (result.contentType() != null) {
            response.setContentType(result.contentType());
        }
        if (result.body() != null) {
            response.getWriter().write(result.body());
        }
    }

    private static final class SetupServlet extends HttpServlet {
        private final SpotifyOAuthServer oauthServer;

        SetupServlet(@Nonnull SpotifyOAuthServer oauthServer) {
            this.oauthServer = oauthServer;
        }

        @Override
        protected void service(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            write(resp, oauthServer.handleSetupRequest(req.getMethod(), req.getQueryString()));
        }
    }

    private static final class SubmitServlet extends HttpServlet {
        private final SpotifyOAuthServer oauthServer;

        SubmitServlet(@Nonnull SpotifyOAuthServer oauthServer) {
            this.oauthServer = oauthServer;
        }

        @Override
        protected void service(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            String body = req.getReader().lines().reduce("", (a, b) -> a + b);
            // Prefer container-parsed form if available.
            if ("POST".equalsIgnoreCase(req.getMethod()) && req.getContentType() != null
                && req.getContentType().toLowerCase().contains("application/x-www-form-urlencoded")) {
                StringBuilder sb = new StringBuilder();
                req.getParameterMap().forEach((key, values) -> {
                    if (values == null) {
                        return;
                    }
                    for (String value : values) {
                        if (sb.length() > 0) {
                            sb.append('&');
                        }
                        sb.append(URLEncoder.encode(key, StandardCharsets.UTF_8))
                            .append('=')
                            .append(URLEncoder.encode(value, StandardCharsets.UTF_8));
                    }
                });
                body = sb.toString();
            }
            write(resp, oauthServer.handleSubmitRequest(req.getMethod(), body));
        }
    }

    private static final class CallbackServlet extends HttpServlet {
        private final SpotifyOAuthServer oauthServer;

        CallbackServlet(@Nonnull SpotifyOAuthServer oauthServer) {
            this.oauthServer = oauthServer;
        }

        @Override
        protected void service(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            write(resp, oauthServer.handleCallbackRequest(req.getMethod(), req.getQueryString()));
        }
    }
}
