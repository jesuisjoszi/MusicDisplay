package com.joszza.spotify;

import com.joszza.spotify.command.SpotifyCommand;
import com.joszza.spotify.config.SpotifySetupConfig;
import com.joszza.spotify.data.SpotifyPlayerComponent;
import com.joszza.spotify.oauth.SpotifyOAuthService;
import com.joszza.spotify.service.SpotifyAlbumArtService;
import com.joszza.spotify.service.SpotifyControlsRegistry;
import com.joszza.spotify.service.SpotifyPollingService;
import com.joszza.spotify.ui.SpotifyHudSupport;
import com.hypixel.hytale.assetstore.AssetPack;
import com.hypixel.hytale.common.plugin.PluginIdentifier;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.event.EventPriority;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.asset.AssetModule;
import com.hypixel.hytale.server.core.asset.AssetPackRegisterEvent;
import com.hypixel.hytale.server.core.asset.common.CommonAssetModule;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.permissions.PermissionsModule;
import com.hypixel.hytale.server.core.permissions.provider.HytalePermissionsProvider;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public final class SpotifyPlugin extends JavaPlugin {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();

    @Nullable
    private static volatile SpotifyPlugin instance;

    @Nullable
    private SpotifySetupConfig setupConfig;

    public SpotifyPlugin(@Nonnull JavaPluginInit init) {
        super(init);
    }

    @Nullable
    public static SpotifyPlugin get() {
        return instance;
    }

    @Nullable
    public SpotifySetupConfig setupConfig() {
        return setupConfig;
    }

    @Override
    protected void setup() {
        instance = this;
        final String modVersion = getManifest().getVersion().toString();
        new HStats("8c974af6-afb8-4153-810a-683b0cf0e004", modVersion);
        LOGGER.atInfo().log("MusicDisplay HStats metrics enabled (v%s)", modVersion);

        setupConfig = new SpotifySetupConfig(getDataDirectory());
        setupConfig.load();
        SpotifySetupConfig.setInstance(setupConfig);
        PermissionsModule.registerPermission(
            SpotifyConstants.PERMISSION_ADMIN,
            HytalePermissionsProvider.GROUP_ADMIN
        );
        SpotifyPlayerComponent.register(this.getEntityStoreRegistry());
        LOGGER.atInfo().log(
            "MusicDisplay setup complete — setup URL host=%s port=%s",
            setupConfig.advertisedHost(),
            setupConfig.setupPort()
        );
    }

    @Override
    protected void start() {
        ensureAssetPackLoaded();
        SpotifyAlbumArtService.syncFromDataDirectory();

        this.getCommandRegistry().registerCommand(new SpotifyCommand());

        this.getEventRegistry().registerGlobal(EventPriority.NORMAL, PlayerReadyEvent.class, event -> {
            Player player = event.getPlayer();
            if (player == null || player.getWorld() == null || player.getReference() == null) {
                return;
            }
            player.getWorld().execute(() -> {
                Ref<EntityStore> ref = player.getReference();
                Store<EntityStore> store = ref.getStore();
                SpotifyCommand.ensureComponent(store, ref);
                SpotifyPlayerComponent state = store.getComponent(ref, SpotifyPlayerComponent.getComponentType());
                if (state != null && state.canShowHud()) {
                    SpotifyPollingService.refreshPlayerNow(ref, store);
                }
            });
        });

        this.getEventRegistry().registerGlobal(EventPriority.NORMAL, PlayerDisconnectEvent.class, event -> {
            PlayerRef playerRef = event.getPlayerRef();
            SpotifyPollingService.clearPlayer(playerRef.getUuid());
            SpotifyControlsRegistry.unregister(playerRef.getUuid());
            Ref<EntityStore> ref = playerRef.getReference();
            if (ref == null || !ref.isValid()) {
                return;
            }
            // PlayerDisconnect often fires off the world thread — never touch Store here.
            Store<EntityStore> store = ref.getStore();
            var world = store.getExternalData().getWorld();
            if (world == null) {
                return;
            }
            world.execute(() -> {
                if (!ref.isValid()) {
                    return;
                }
                Player player = store.getComponent(ref, Player.getComponentType());
                if (player != null) {
                    SpotifyHudSupport.removeHud(player, playerRef);
                }
            });
        });

        SpotifyPollingService.start();
        try {
            SpotifyOAuthService.tryHookNitrado(this);
        } catch (NoClassDefFoundError e) {
            LOGGER.atInfo().log("Nitrado:WebServer soft-dep skipped");
        }
        LOGGER.atInfo().log("MusicDisplay started — use /musicdisplay or /msd");
    }

    @Override
    protected void shutdown() {
        try {
            SpotifyOAuthService.unhookNitrado(this);
        } catch (NoClassDefFoundError ignored) {
            // soft-dep absent
        }
        SpotifyOAuthService.shutdown();
        SpotifySetupConfig.setInstance(null);
        instance = null;
    }

    private void ensureAssetPackLoaded() {
        if (!this.getManifest().includesAssetPack()) {
            return;
        }
        String packId = new PluginIdentifier(this.getManifest()).toString();
        AssetPack pack = AssetModule.get().getAssetPack(packId);
        if (pack == null) {
            LOGGER.atWarning().log("Spotify asset pack %s not found in AssetModule", packId);
            return;
        }
        HytaleServer.get()
            .getEventBus()
            .<Void, AssetPackRegisterEvent>dispatchFor(AssetPackRegisterEvent.class)
            .dispatch(new AssetPackRegisterEvent(pack));
        CommonAssetModule commonAssets = CommonAssetModule.get();
        if (commonAssets != null) {
            // Load into the registry only — do not broadcast RequestCommonAssetsRebuild while
            // players may already be in Playing (that triggers WorldLoadProgress disconnects).
            commonAssets.loadCommonAssets(pack, System.nanoTime());
        }
    }
}
