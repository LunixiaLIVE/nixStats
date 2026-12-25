package net.lunix.nixstats;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.stats.Stat;
import net.minecraft.stats.StatType;
import net.minecraft.stats.Stats;
import net.minecraft.stats.StatsCounter;

import java.util.HashMap;
import java.util.Map;

/**
 * Session mode: how much each stat has gone up since the session started. A session starts
 * on joining a world or server, or on the Reset Session key. Its starting point is a snapshot
 * of every stat; a session value is the stat now minus the stat in the snapshot.
 */
public final class Session {

    private static Object connection;              // the connection the current session belongs to
    private static Map<Stat<?>, Integer> start;    // null until the snapshot has been taken

    private Session() {}

    /** Call every client tick while a player exists. */
    static void tick(Minecraft mc) {
        Object conn = mc.getConnection();
        if (conn != connection) {        // joined somewhere new: new session
            connection = conn;
            start = null;
        }
        if (start != null || conn == null) return;
        StatsCounter stats = StatSidebar.liveStats(mc);
        // Play time counts up from the moment you join, so above 0 means the server's stats
        // have arrived. A snapshot taken before that would count all-time totals as this session.
        if (stats == null || stats.getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) <= 0) return;
        try {
            Map<Stat<?>, Integer> snap = new HashMap<>();
            for (StatType<?> type : BuiltInRegistries.STAT_TYPE)
                for (Stat<?> s : type) snap.put(s, stats.getValue(s));
            start = snap;
        } catch (RuntimeException e) {
            // Singleplayer: the integrated server added a stat mid-snapshot. Try again next tick.
        }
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
     * {@code live} as seen from the session start: each value minus its snapshot value, never
     * below 0. Anything that reads stats through it (single stats, combos, totals, K/D) gets
     * its session number without knowing about sessions. A stat missing from the snapshot
     * didn't exist yet, so it started at 0.
     */
    public static StatsCounter view(StatsCounter live) {
        Map<Stat<?>, Integer> snap = start;
        return new StatsCounter() {
            @Override
            public int getValue(Stat<?> stat) {
                int before = snap != null ? snap.getOrDefault(stat, 0) : 0;
                return Math.max(0, live.getValue(stat) - before);
            }
        };
    }
}
