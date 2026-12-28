package net.lunix.nixstats;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.stats.Stat;
import net.minecraft.stats.StatType;
import net.minecraft.stats.Stats;
import net.minecraft.stats.StatsCounter;

/**
 * Session mode: how much each stat has gone up since the session started. A session starts
 * on joining a world or server, or on the Reset Session key. Its starting point is a snapshot
 * of every stat; a session value is the stat now minus the stat in the snapshot.
 */
public final class Session {

    private static ClientPacketListener connection;  // the connection the current session belongs to
    // Every stat that was above 0 at the start; a stat not in it started at 0. Null until the
    // snapshot has been taken.
    private static Object2IntMap<Stat<?>> start;

    // The last view() result, reused while neither the live stats nor the snapshot change.
    private static StatsCounter viewLive;
    private static Object2IntMap<Stat<?>> viewStart;
    private static StatsCounter view;

    private Session() {}

    /** Call every client tick while a player exists. */
    static void tick(Minecraft mc) {
        ClientPacketListener conn = mc.getConnection();
        if (conn != connection) {        // joined somewhere new: new session
            connection = conn;
            start = null;
        }
        if (start != null || conn == null) return;
        StatsCounter stats = StatSidebar.clientStats(mc);
        // Play time counts up from the moment you join, so above 0 means the server's stats
        // have arrived. A snapshot taken before that would count all-time totals as this session.
        if (stats == null || stats.getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) <= 0) return;
        Object2IntMap<Stat<?>> snap = new Object2IntOpenHashMap<>();
        for (StatType<?> type : BuiltInRegistries.STAT_TYPE)
            for (Stat<?> s : type) {
                int v = stats.getValue(s);
                if (v > 0) snap.put(s, v);
            }
        start = snap;
    }

    /** Start the session over from the stats as they are now (taken on the next tick). */
    public static void reset() {
        start = null;
    }

    /** False until the snapshot has been taken; session rows read 0 until then. */
    public static boolean ready() {
        return start != null;
    }

    /**
     * The live stats as seen from the session start: each value minus its snapshot value,
     * never below 0. Anything that reads stats through it (single stats, combos, totals, K/D)
     * gets its session number without knowing about sessions. The view is built once and
     * reused, because every StatsCounter makes its own (unused) map when it's created and
     * this is called for each session row every frame.
     */
    public static StatsCounter view(StatsCounter live) {
        if (view == null || live != viewLive || start != viewStart) {
            Object2IntMap<Stat<?>> snap = start;
            viewLive  = live;
            viewStart = snap;
            view = new StatsCounter() {
                @Override
                public int getValue(Stat<?> stat) {
                    int before = snap != null ? snap.getInt(stat) : 0;
                    return Math.max(0, live.getValue(stat) - before);
                }
            };
        }
        return view;
    }
}
