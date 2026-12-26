package net.lunix.nixstats;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementTree;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Advancement reads for the sidebar and picker, covering vanilla, datapack and modded
 * advancements alike with no special-casing.
 *
 * <p>Unlike stats, which always come from the client's copy, advancements read the
 * integrated server in single-player: its tree holds every advancement, hidden ones included,
 * so totals count them all. On a server they come from the client's synced tree and progress,
 * which only hold what the server has made visible.
 *
 * <p>Those single-player reads come from the client thread while the server thread owns
 * the data. That's safe enough here: the server only adds to a player's progress map when
 * advancements load (world load, /reload); in play it updates entries in place.
 */
public final class Advancements {

    private Advancements() {}

    /** The integrated server's copy of the player in single-player, or null. */
    private static ServerPlayer serverPlayer(Minecraft mc) {
        MinecraftServer srv = mc.getSingleplayerServer();
        return srv != null && mc.player != null ? srv.getPlayerList().getPlayer(mc.player.getUUID()) : null;
    }

    /** The client's synced advancements, or null if not connected. */
    private static ClientAdvancements clientAdvancements(Minecraft mc) {
        return mc.getConnection() != null ? mc.getConnection().getAdvancements() : null;
    }

    /** The client's advancement tree (all advancements the server has sent), or null if not in a world. */
    private static AdvancementTree clientTree(Minecraft mc) {
        ClientAdvancements ca = clientAdvancements(mc);
        return ca != null ? ca.tree() : null;
    }

    /**
     * The advancement tree to enumerate from: the integrated server's in single-player, so
     * totals count every advancement, hidden ones included; otherwise the client's synced tree,
     * which only holds what the server has made visible. Null if neither is available yet.
     */
    public static AdvancementTree bestTree(Minecraft mc) {
        MinecraftServer srv = mc.getSingleplayerServer();
        if (srv != null) return srv.getAdvancements().tree();
        return clientTree(mc);
    }

    /**
     * Every advancement that has a display — i.e. the ones shown on the vanilla advancements
     * screen. This naturally drops the hundreds of {@code minecraft:recipes/...} and hidden
     * backing advancements, matching what a player thinks of as "advancements".
     */
    public static List<AdvancementHolder> displayable(Minecraft mc) {
        AdvancementTree tree = bestTree(mc);
        if (tree == null) return List.of();
        List<AdvancementHolder> out = new ArrayList<>();
        for (AdvancementNode node : tree.nodes()) {
            AdvancementHolder h = node.holder();
            if (h.value().display().isPresent()) out.add(h);
        }
        return out;
    }

    /** Resolve a single advancement by its string id, or null. */
    public static AdvancementHolder byId(Minecraft mc, String id) {
        if (id == null) return null;
        Identifier loc = Identifier.tryParse(id);
        if (loc == null) return null;
        AdvancementTree tree = bestTree(mc);
        if (tree == null) return null;
        AdvancementNode node = tree.get(loc);
        return node != null ? node.holder() : null;
    }

    /** Progress for one advancement: integrated server in single-player, else the synced client map. */
    public static AdvancementProgress progress(Minecraft mc, AdvancementHolder holder) {
        if (holder == null) return null;
        ServerPlayer sp = serverPlayer(mc);
        if (sp != null) return sp.getAdvancements().getOrStartProgress(holder);
        ClientAdvancements ca = clientAdvancements(mc);
        return ca != null ? ca.progress().get(holder) : null;
    }

    public static boolean isDone(AdvancementProgress p) {
        return p != null && p.isDone();
    }

    /**
     * Done/total counts over displayable advancements. A null/blank namespace means the grand
     * total across everything; otherwise only advancements in that namespace (e.g. "minecraft",
     * a datapack's namespace, or a mod id) are counted. Returns {@code [done, total]}.
     */
    public static int[] total(Minecraft mc, String namespace) {
        AdvancementTree tree = bestTree(mc);
        if (tree == null) return new int[]{0, 0};
        boolean scoped = namespace != null && !namespace.isEmpty();

        // Resolve the progress source once, so a big tree isn't re-scanned per advancement.
        ServerPlayer sp = serverPlayer(mc);
        Map<AdvancementHolder, AdvancementProgress> clientProgress = null;
        if (sp == null) {
            ClientAdvancements ca = clientAdvancements(mc);
            if (ca != null) clientProgress = ca.progress();
        }

        // Straight over the tree, skipping what has no display (recipe unlocks and the like):
        // this runs every frame per total row, so no list is built just to walk it once.
        int done = 0, tot = 0;
        for (AdvancementNode node : tree.nodes()) {
            AdvancementHolder h = node.holder();
            if (h.value().display().isEmpty()) continue;
            if (scoped && !h.id().getNamespace().equals(namespace)) continue;
            tot++;
            AdvancementProgress p = sp != null
                ? sp.getAdvancements().getOrStartProgress(h)
                : (clientProgress != null ? clientProgress.get(h) : null);
            if (p != null && p.isDone()) done++;
        }
        return new int[]{done, tot};
    }

    /**
     * Icon for a per-namespace total: that namespace's root (tab) advancement icon — the same
     * icon the vanilla advancements screen shows as its tab. Falls back to the first displayable
     * advancement in the namespace, then EMPTY.
     */
    public static ItemStack namespaceRootIcon(Minecraft mc, String namespace) {
        AdvancementTree tree = bestTree(mc);
        if (tree == null) return ItemStack.EMPTY;
        for (AdvancementNode node : tree.roots()) {
            AdvancementHolder h = node.holder();
            if (h.id().getNamespace().equals(namespace) && h.value().display().isPresent())
                return icon(h.value().display().get());
        }
        for (AdvancementHolder h : displayable(mc)) {
            if (h.id().getNamespace().equals(namespace))
                return icon(h.value().display().get());
        }
        return ItemStack.EMPTY;
    }

    /** An advancement's icon as a fresh stack. */
    public static ItemStack icon(DisplayInfo display) {
        return display.icon().create();
    }

    /** Advancement title as plain text, or the id if it somehow has no display. */
    public static String title(AdvancementHolder h) {
        return h.value().display()
            .map(d -> d.title().getString())
            .orElse(h.id().toString());
    }

    /**
     * Displayable advancements grouped by namespace for the picker's collapsible tree.
     * Namespaces are sorted; each namespace's items are {id, title} sorted by title.
     */
    public static Map<String, List<String[]>> groupedByNamespace(Minecraft mc) {
        Map<String, List<String[]>> map = new TreeMap<>();
        for (AdvancementHolder h : displayable(mc)) {
            map.computeIfAbsent(h.id().getNamespace(), k -> new ArrayList<>())
               .add(new String[]{h.id().toString(), title(h)});
        }
        for (List<String[]> v : map.values()) v.sort(Comparator.comparing(a -> a[1]));
        return map;
    }
}
