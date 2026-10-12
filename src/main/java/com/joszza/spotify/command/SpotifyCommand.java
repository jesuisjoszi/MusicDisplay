package com.joszza.spotify.command;

import com.joszza.spotify.SpotifyConstants;
import com.joszza.spotify.config.SpotifySetupConfig;
import com.joszza.spotify.data.SpotifyPlayerComponent;
import com.joszza.spotify.oauth.SpotifyOAuthService;
import com.joszza.spotify.service.SpotifyPlaybackSupport;
import com.joszza.spotify.service.SpotifyPollingService;
import com.joszza.spotify.ui.SpotifyControlPage;
import com.joszza.spotify.ui.SpotifyControlsPage;
import com.joszza.spotify.ui.SpotifyHudSupport;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;

/**
 * Root {@code /musicdisplay} (alias {@code /msd}) command. Bare command opens settings;
 * playback and HUD actions are subcommands.
 */
public final class SpotifyCommand extends SpotifyAccessiblePlayerCommand {
    public SpotifyCommand() {
        super(SpotifyConstants.COMMAND_ROOT, "spotify.spotify.command.desc");
        this.addAliases(SpotifyConstants.COMMAND_ALIAS_SHORT);

        this.addSubCommand(new ControlsSubCommand());
        this.addSubCommand(new AuthSubCommand());
        this.addSubCommand(new AdminSubCommand());
        this.addSubCommand(new PlaybackSubCommand("next", SpotifyPlaybackSupport.Action.NEXT));
        this.addSubCommand(new PlaybackSubCommand("skip", SpotifyPlaybackSupport.Action.NEXT));
        this.addSubCommand(new PlaybackSubCommand("prev", SpotifyPlaybackSupport.Action.PREVIOUS));
        this.addSubCommand(new PlaybackSubCommand("previous", SpotifyPlaybackSupport.Action.PREVIOUS));
        this.addSubCommand(new PlaybackSubCommand("play", SpotifyPlaybackSupport.Action.PLAY));
        this.addSubCommand(new PlaybackSubCommand("pause", SpotifyPlaybackSupport.Action.PAUSE));
        this.addSubCommand(new PlaybackSubCommand("stop", SpotifyPlaybackSupport.Action.PAUSE));
        this.addSubCommand(new ToggleHudSubCommand());
        this.addSubCommand(new HideHudSubCommand());
    }

    @Override
    protected void execute(
        @Nonnull CommandContext context,
        @Nonnull Store<EntityStore> store,
        @Nonnull Ref<EntityStore> ref,
        @Nonnull PlayerRef playerRef,
        @Nonnull World world
    ) {
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null) {
            return;
        }
        ensureComponent(store, ref);
        openControlPage(store, ref, playerRef, player);
    }

    private static void openControlPage(
        @Nonnull Store<EntityStore> store,
        @Nonnull Ref<EntityStore> ref,
        @Nonnull PlayerRef playerRef,
        @Nonnull Player player
    ) {
        if (player.getPageManager().getCustomPage() != null) {
            player.getPageManager().setPage(ref, store, com.hypixel.hytale.protocol.packets.interface_.Page.None);
        }
        player.getPageManager().openCustomPage(ref, store, new SpotifyControlPage(playerRef));
    }

    private static void openControlsPage(
        @Nonnull Store<EntityStore> store,
        @Nonnull Ref<EntityStore> ref,
        @Nonnull PlayerRef playerRef,
        @Nonnull Player player
    ) {
        if (player.getPageManager().getCustomPage() != null) {
            playerRef.sendMessage(Message.translation("spotify.spotify.command.closeOtherUi"));
            return;
        }
        player.getPageManager().openCustomPage(ref, store, new SpotifyControlsPage(playerRef));
        SpotifyPollingService.refreshPlayerNow(ref, store);
    }

    private static void runPlayback(
        @Nonnull Store<EntityStore> store,
        @Nonnull Ref<EntityStore> ref,
        @Nonnull PlayerRef playerRef,
        @Nonnull SpotifyPlaybackSupport.Action action
    ) {
        SpotifyPlayerComponent state = store.getComponent(ref, SpotifyPlayerComponent.getComponentType());
        if (state == null) {
            return;
        }
        SpotifyPlaybackSupport.Result result = SpotifyPlaybackSupport.run(state, action);
        SpotifyPlaybackSupport.apply(playerRef, ref, store, state, result);
    }

    public static void ensureComponent(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref) {
        if (store.getComponent(ref, SpotifyPlayerComponent.getComponentType()) == null) {
            store.addComponent(ref, SpotifyPlayerComponent.getComponentType(), new SpotifyPlayerComponent());
        }
    }

    private static final class AuthSubCommand extends SpotifyAccessiblePlayerCommand {
        private final RequiredArg<String> codeArg =
            this.withRequiredArg("code", "spotify.spotify.command.auth.code.desc", ArgTypes.STRING);

        AuthSubCommand() {
            super("auth", "spotify.spotify.command.auth.desc");
        }

        @Override
        protected void execute(
            @Nonnull CommandContext context,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef,
            @Nonnull World world
        ) {
            UUIDComponent uuidComponent = store.getComponent(ref, UUIDComponent.getComponentType());
            if (uuidComponent == null) {
                return;
            }
            ensureComponent(store, ref);
            String code = context.get(codeArg);
            SpotifyOAuthService.completeWithCode(playerRef, uuidComponent, code != null ? code : "");
        }
    }

    private static final class ControlsSubCommand extends SpotifyAccessiblePlayerCommand {
        ControlsSubCommand() {
            super("controls", "spotify.spotify.command.controls.desc");
        }

        @Override
        protected void execute(
            @Nonnull CommandContext context,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef,
            @Nonnull World world
        ) {
            Player player = store.getComponent(ref, Player.getComponentType());
            if (player == null) {
                return;
            }
            ensureComponent(store, ref);
            openControlsPage(store, ref, playerRef, player);
        }
    }

    private static final class PlaybackSubCommand extends SpotifyAccessiblePlayerCommand {
        @Nonnull
        private final SpotifyPlaybackSupport.Action action;

        PlaybackSubCommand(@Nonnull String name, @Nonnull SpotifyPlaybackSupport.Action action) {
            super(name, "spotify.spotify.command.playback.desc");
            this.action = action;
        }

        @Override
        protected void execute(
            @Nonnull CommandContext context,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef,
            @Nonnull World world
        ) {
            ensureComponent(store, ref);
            runPlayback(store, ref, playerRef, action);
        }
    }

    private static final class ToggleHudSubCommand extends SpotifyAccessiblePlayerCommand {
        ToggleHudSubCommand() {
            super("toggle", "spotify.spotify.command.toggle.desc");
        }

        @Override
        protected void execute(
            @Nonnull CommandContext context,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef,
            @Nonnull World world
        ) {
            Player player = store.getComponent(ref, Player.getComponentType());
            if (player == null) {
                return;
            }
            ensureComponent(store, ref);
            SpotifyPlayerComponent state = store.getComponent(ref, SpotifyPlayerComponent.getComponentType());
            if (state == null) {
                return;
            }
            boolean enabled = !state.isHudEnabled();
            state.setHudEnabled(enabled);
            if (enabled) {
                playerRef.sendMessage(Message.translation("spotify.spotify.command.enabled"));
                SpotifyPollingService.refreshPlayerNow(ref, store);
            } else {
                SpotifyHudSupport.removeHud(player, playerRef);
                playerRef.sendMessage(Message.translation("spotify.spotify.command.disabled"));
            }
        }
    }

    private static final class HideHudSubCommand extends SpotifyAccessiblePlayerCommand {
        HideHudSubCommand() {
            super("hide", "spotify.spotify.command.hide.desc");
            this.addAliases("off");
        }

        @Override
        protected void execute(
            @Nonnull CommandContext context,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef,
            @Nonnull World world
        ) {
            Player player = store.getComponent(ref, Player.getComponentType());
            if (player == null) {
                return;
            }
            ensureComponent(store, ref);
            SpotifyPlayerComponent state = store.getComponent(ref, SpotifyPlayerComponent.getComponentType());
            if (state != null) {
                state.setHudEnabled(false);
            }
            SpotifyHudSupport.removeHud(player, playerRef);
            playerRef.sendMessage(Message.translation("spotify.spotify.command.disabled"));
        }
    }

    private static final class AdminSubCommand extends AbstractPlayerCommand {
        AdminSubCommand() {
            super("admin", "spotify.spotify.command.admin.desc");
            this.setPermissionGroups("hytale:Admin");
            this.requirePermission(SpotifyConstants.PERMISSION_ADMIN);
            this.addSubCommand(new AdminHostSubCommand());
            this.addSubCommand(new AdminPortSubCommand());
            this.addSubCommand(new AdminResetSubCommand());
        }

        @Override
        protected void execute(
            @Nonnull CommandContext context,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef,
            @Nonnull World world
        ) {
            sendAdminStatus(playerRef);
        }
    }

    private static final class AdminHostSubCommand extends AbstractPlayerCommand {
        private final RequiredArg<String> hostArg =
            this.withRequiredArg("host", "spotify.spotify.command.admin.host.arg", ArgTypes.STRING);

        AdminHostSubCommand() {
            super("host", "spotify.spotify.command.admin.host.desc");
            this.setPermissionGroups("hytale:Admin");
            this.requirePermission(SpotifyConstants.PERMISSION_ADMIN);
        }

        @Override
        protected void execute(
            @Nonnull CommandContext context,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef,
            @Nonnull World world
        ) {
            SpotifySetupConfig config = SpotifySetupConfig.get();
            if (config == null) {
                return;
            }
            String host = context.get(hostArg);
            if (host == null || host.isBlank()) {
                playerRef.sendMessage(Message.translation("spotify.spotify.command.admin.hostInvalid"));
                return;
            }
            config.setSetupHost(host);
            config.save();
            playerRef.sendMessage(
                Message.translation("spotify.spotify.command.admin.hostSet")
                    .param("host", config.advertisedHost())
            );
            sendAdminStatus(playerRef);
        }
    }

    private static final class AdminPortSubCommand extends AbstractPlayerCommand {
        private final RequiredArg<Integer> portArg =
            this.withRequiredArg("port", "spotify.spotify.command.admin.port.arg", ArgTypes.INTEGER);

        AdminPortSubCommand() {
            super("port", "spotify.spotify.command.admin.port.desc");
            this.setPermissionGroups("hytale:Admin");
            this.requirePermission(SpotifyConstants.PERMISSION_ADMIN);
        }

        @Override
        protected void execute(
            @Nonnull CommandContext context,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef,
            @Nonnull World world
        ) {
            SpotifySetupConfig config = SpotifySetupConfig.get();
            if (config == null) {
                return;
            }
            Integer port = context.get(portArg);
            if (port == null || !config.setSetupPort(port)) {
                playerRef.sendMessage(Message.translation("spotify.spotify.command.admin.portInvalid"));
                return;
            }
            config.save();
            boolean ok = SpotifyOAuthService.restartServer();
            if (ok) {
                playerRef.sendMessage(
                    Message.translation("spotify.spotify.command.admin.portSet")
                        .param("port", String.valueOf(config.setupPort()))
                );
            } else {
                playerRef.sendMessage(
                    Message.translation("spotify.spotify.oauth.serverFailed")
                        .param("port", String.valueOf(config.setupPort()))
                );
            }
            sendAdminStatus(playerRef);
        }
    }

    private static final class AdminResetSubCommand extends AbstractPlayerCommand {
        AdminResetSubCommand() {
            super("reset", "spotify.spotify.command.admin.reset.desc");
            this.setPermissionGroups("hytale:Admin");
            this.requirePermission(SpotifyConstants.PERMISSION_ADMIN);
        }

        @Override
        protected void execute(
            @Nonnull CommandContext context,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef,
            @Nonnull World world
        ) {
            SpotifySetupConfig config = SpotifySetupConfig.get();
            if (config == null) {
                return;
            }
            config.reset();
            config.save();
            boolean ok = SpotifyOAuthService.restartServer();
            playerRef.sendMessage(Message.translation("spotify.spotify.command.admin.resetDone"));
            if (!ok) {
                playerRef.sendMessage(
                    Message.translation("spotify.spotify.oauth.serverFailed")
                        .param("port", String.valueOf(config.setupPort()))
                );
            }
            sendAdminStatus(playerRef);
        }
    }

    private static void sendAdminStatus(@Nonnull PlayerRef playerRef) {
        SpotifySetupConfig config = SpotifySetupConfig.get();
        if (config == null) {
            return;
        }
        playerRef.sendMessage(
            Message.translation("spotify.spotify.command.admin.status")
                .param("host", config.advertisedHost())
                .param("port", String.valueOf(config.setupPort()))
                .param("url", config.exampleSetupUrl())
                .param("redirect", SpotifyConstants.REDIRECT_URI)
        );
        if (config.isRemoteSetupHost()) {
            playerRef.sendMessage(Message.translation("spotify.spotify.command.admin.remoteNote"));
        }
    }
}
