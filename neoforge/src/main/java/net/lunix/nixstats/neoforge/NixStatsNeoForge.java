package net.lunix.nixstats.neoforge;

import net.lunix.nixstats.NixStatsClient;
import net.lunix.nixstats.StatSidebar;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = NixStatsClient.MOD_ID, dist = Dist.CLIENT)
public class NixStatsNeoForge {

    private static final Identifier HUD_ID =
        Identifier.fromNamespaceAndPath(NixStatsClient.MOD_ID, "nixstats_hud");

    public NixStatsNeoForge(IEventBus modBus) {
        NixStatsClient.loadConfig(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get());

        // Mod-bus registration events
        modBus.addListener(this::onRegisterHudLayers);
        modBus.addListener(this::onRegisterKeyMappings);

        // Game-bus runtime events
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
        NeoForge.EVENT_BUS.addListener(this::onRegisterClientCommands);
    }

    private void onRegisterHudLayers(RegisterHudLayersEvent event) {
        event.registerAboveAll(HUD_ID, StatSidebar::renderHud);
    }

    private void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        KeyMapping key = NixStatsClient.createConfigKey();
        event.registerCategory(NixStatsClient.getConfigCategory());
        event.register(key);
        event.register(NixStatsClient.createToggleKey());
        event.register(NixStatsClient.createSessionViewKey());
        event.register(NixStatsClient.createSessionResetKey());
    }

    private void onClientTick(ClientTickEvent.Post event) {
        NixStatsClient.clientTick(Minecraft.getInstance());
    }

    private void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        NixStatsClient.registerClientCommand(event.getDispatcher());
    }
}
