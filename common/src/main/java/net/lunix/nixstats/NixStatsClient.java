package net.lunix.nixstats;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.lunix.nixstats.screen.NixStatsConfigScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.Stats;

import java.nio.file.Path;

/**
 * Common (loader-agnostic) client logic for nixStats. No mod-loader API here —
 * the Fabric and NeoForge entrypoints wire their native client events and call
 * these handlers.
 */
public final class NixStatsClient {

    public static final String MOD_ID = "nixstats";
    public static final int PHANTOM_THRESHOLD = 72000;   // ticks awake before phantoms can spawn (3 in-game days)

    private static int lastRemaining = PHANTOM_THRESHOLD;
    private static int syncTick      = 0;
    private static ClientPacketListener syncConnection;   // the connection the sync timer belongs to
    private static KeyMapping openConfigKey;
    private static KeyMapping toggleHudKey;
    private static KeyMapping sessionViewKey;
    private static KeyMapping sessionResetKey;
    private static KeyMapping.Category configCategory;
    private static boolean openConfigRequested = false;

    private NixStatsClient() {}

    public static int getLastRemaining() {
        return lastRemaining;
    }

    /** The shared "nixStats" keybind category. NeoForge registers it with its key event. */
    public static KeyMapping.Category getConfigCategory() {
        return category();
    }

    public static void loadConfig(Path configDir) {
        NixStatsConfig.init(configDir);
        NixStatsConfig.load();
    }

    /** Build the (unbound) open-config keybind. The platform registers it. */
    public static KeyMapping createConfigKey() {
        openConfigKey = new KeyMapping("key.nixstats.config", InputConstants.UNKNOWN.getValue(), category());
        return openConfigKey;
    }

    /** Build the (unbound) show/hide keybind. The platform registers it. */
    public static KeyMapping createToggleKey() {
        toggleHudKey = new KeyMapping("key.nixstats.toggle", InputConstants.UNKNOWN.getValue(), category());
        return toggleHudKey;
    }

    /** Build the (unbound) Total/Session view toggle. The platform registers it. */
    public static KeyMapping createSessionViewKey() {
        sessionViewKey = new KeyMapping("key.nixstats.session_view", InputConstants.UNKNOWN.getValue(), category());
        return sessionViewKey;
    }

    /** Build the (unbound) Reset Session key. The platform registers it. */
    public static KeyMapping createSessionResetKey() {
        sessionResetKey = new KeyMapping("key.nixstats.session_reset", InputConstants.UNKNOWN.getValue(), category());
        return sessionResetKey;
    }

    /** The "nixStats" keybind category, made once on first use, whichever caller asks first. */
    private static KeyMapping.Category category() {
        if (configCategory == null) {
            configCategory = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "config")
            );
        }
        return configCategory;
    }

    /** Per-client-tick logic. Call from the loader's end-client-tick event. */
    public static void clientTick(Minecraft client) {
        if (client.player == null) return;

        Session.tick(client);

        // Phantom timer: from the client's copy, like every other stat
        int ticksSinceRest = StatSidebar.clientStats(client).getValue(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
        lastRemaining = Math.max(0, PHANTOM_THRESHOLD - ticksSinceRest);

        // Ask for stats on joining (singleplayer or server), then every syncInterval seconds.
        // Floor of 1s: a hand-edited config of 0 would otherwise request every tick.
        ClientPacketListener conn = client.getConnection();
        if (conn != null) {
            boolean joined = conn != syncConnection;
            syncConnection = conn;
            if (joined || ++syncTick >= Math.max(1, NixStatsConfig.get().syncInterval) * 20) {
                syncTick = 0;
                conn.send(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.REQUEST_STATS));
            }
        }

        if (openConfigKey != null && openConfigKey.consumeClick()) {
            client.execute(NixStatsClient::openConfig);
        }

        // Show/hide the HUD; persists so it stays hidden across sessions.
        if (toggleHudKey != null && toggleHudKey.consumeClick()) {
            NixStatsConfig cfg = NixStatsConfig.get();
            cfg.hudHidden = !cfg.hudHidden;
            NixStatsConfig.save();
        }

        // Total/Session view for the rows that follow the hotkey; persists like show/hide.
        if (sessionViewKey != null && sessionViewKey.consumeClick()) {
            NixStatsConfig cfg = NixStatsConfig.get();
            cfg.sessionView = !cfg.sessionView;
            NixStatsConfig.save();
            client.player.sendOverlayMessage(Component.literal(
                cfg.sessionView ? "nixStats: Session view" : "nixStats: Total view"));
        }

        if (sessionResetKey != null && sessionResetKey.consumeClick()) {
            Session.reset();
            client.player.sendOverlayMessage(Component.literal("nixStats: session reset"));
        }

        // The /nixstats command sets this flag; open the screen here (on the client tick)
        // so it isn't clobbered by the chat screen closing right after the command runs.
        if (openConfigRequested) {
            openConfigRequested = false;
            client.execute(NixStatsClient::openConfig);
        }
    }

    /** Open the config screen. */
    public static void openConfig() {
        Minecraft.getInstance().setScreenAndShow(new NixStatsConfigScreen(null));
    }

    /**
     * Register the {@code /nixstats} client command, which opens the config screen.
     * Source-type agnostic so it works on both Fabric's client dispatcher and NeoForge's.
     */
    public static <S> void registerClientCommand(CommandDispatcher<S> dispatcher) {
        dispatcher.register(
            LiteralArgumentBuilder.<S>literal("nixstats")
                .executes(ctx -> {
                    openConfigRequested = true;
                    return 1;
                })
        );
    }
}
