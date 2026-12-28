package net.lunix.nixstats;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.Stat;
import net.minecraft.stats.StatFormatter;
import net.minecraft.stats.StatType;
import net.minecraft.stats.Stats;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class StatSidebar {

    private static final int BORDER    = 1;
    private static final int TITLE_H   = 11;
    private static final int ROW_H     = 16;
    private static final int PAD_L     = 3;
    private static final int ICON_SLOT = 12;   // icons scaled to 12x12
    // The gap between icon and label is cfg.iconGap now; its old fixed value of 3 is the config default.

    /**
     * Total width the middle (label) column occupies, trailing gap included.
     *
     * When no row populates it, the column collapses to cfg.emptyLabelWidth
     * and the trailing gap is dropped entirely. Otherwise a 4px gutter would survive
     * even at width 0 and the column could never truly disappear.
     */
    private static int labelColTotalPx(NixStatsConfig cfg, int maxLabelPx, float scale) {
        if (maxLabelPx <= 0) return Math.round(cfg.emptyLabelWidth * scale);
        return maxLabelPx + Math.round(4 * scale);
    }

    /**
     * Narrowest the frame may be: enough to hold its own title bar.
     *
     * This used to be a flat 80px, which was wider than a fully collapsed HUD, so an
     * emptied label column made no visible difference. Sizing the floor to the title
     * instead lets the frame shrink to whatever the content actually needs.
     */
    private static int minFrameWPx(NixStatsConfig cfg, Font font, float scale, float trs, int b) {
        String title = hudTitle(cfg);
        return 2 * b + Math.round(font.width(title) * trs) + Math.round(8 * scale);
    }

    public static int computeFrameWPx(NixStatsConfig cfg, Font font, Minecraft mc, float scale) {
        float trs      = scale * Math.max(0.1f, cfg.textScale);
        int b          = Math.max(1, Math.round(BORDER * scale));
        int padLPx     = Math.round(PAD_L * scale);
        int iconSlotPx = Math.round(ICON_SLOT * scale);
        int iconGapPx  = Math.round(cfg.iconGap * scale);
        int rightPadPx = Math.round(4 * scale);
        int maxLabelPx = 0;
        int maxValuePx = 0;
        if (cfg.stats != null) {
            for (StatEntry entry : cfg.stats) {
                String lbl = StatEntry.displayLabel(entry, cfg.statNameMode);
                maxLabelPx = Math.max(maxLabelPx, labelColPx(font, lbl, cfg, trs));
                int raw = readStatValue(entry, mc);
                maxValuePx = Math.max(maxValuePx, Math.round((font.width(displayValue(entry, raw, cfg.abbreviateValues)) + cfg.valuePad) * trs));
            }
        }
        int col1Px = padLPx + iconSlotPx + iconGapPx + labelColTotalPx(cfg, maxLabelPx, scale);
        int col2Px = maxValuePx + rightPadPx;
        return Math.max(minFrameWPx(cfg, font, scale, trs, b), 2 * b + col1Px + col2Px);
    }

    public static int frameH(NixStatsConfig cfg) {
        int n = cfg.stats != null ? cfg.stats.size() : 1;
        return 2 * BORDER + TITLE_H + BORDER + n * ROW_H + 2;
    }

    private static final int COL_BORDER   = 0xFF636363;
    private static final int COL_BG       = 0xFF1E1E1E;
    private static final int COL_TITLE_BG = 0xFF2A2A2A;
    private static final int COL_LABEL    = 0xFFCCCCCC;
    private static final int COL_VALUE    = 0xFFFFFFFF;

    public static void render(GuiGraphicsExtractor g, int x, int y, float scale, NixStatsConfig cfg) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        float trs = scale * Math.max(0.1f, cfg.textScale);
        float op  = Math.max(0f, Math.min(1f, cfg.hudOpacity));   // fades background/frame; text & icons stay opaque

        int b          = Math.max(1, Math.round(BORDER * scale));
        int th         = Math.round(TITLE_H * scale);
        int rh         = Math.round(ROW_H * scale);
        int padLPx     = Math.round(PAD_L * scale);
        int iconSlotPx = Math.round(ICON_SLOT * scale);
        int iconGapPx  = Math.round(cfg.iconGap * scale);
        int rightPadPx = Math.round(4 * scale);
        float iconScale = (ICON_SLOT / 16f) * scale;

        List<StatEntry> stats = cfg.stats;

        // Pre-pass: read all values and compute column widths
        int maxLabelPx = 0, maxValuePx = 0;
        int[] rawValues = null;
        String[] valStrs = null;
        int[] valColors = null;
        if (stats != null && !stats.isEmpty()) {
            rawValues = new int[stats.size()];
            valStrs   = new String[stats.size()];
            valColors = new int[stats.size()];
            for (int i = 0; i < stats.size(); i++) {
                StatEntry e = stats.get(i);
                rawValues[i] = readStatValue(e, mc);
                valStrs[i]   = displayValue(e, rawValues[i], cfg.abbreviateValues);
                valColors[i] = getValueColor(e, rawValues[i], cfg);
                maxLabelPx = Math.max(maxLabelPx, labelColPx(font, StatEntry.displayLabel(e, cfg.statNameMode), cfg, trs));
                maxValuePx = Math.max(maxValuePx, Math.round((font.width(valStrs[i]) + cfg.valuePad) * trs));
            }
        }

        int col1Px = padLPx + iconSlotPx + iconGapPx + labelColTotalPx(cfg, maxLabelPx, scale);
        int col2Px = maxValuePx + rightPadPx;
        int sw = Math.max(minFrameWPx(cfg, font, scale, trs, b), 2 * b + col1Px + col2Px);
        int sh = Math.round(frameH(cfg) * scale);

        // Border + background
        g.fill(x, y, x + sw, y + sh, withOpacity(COL_BORDER, op));
        g.fill(x + b, y + b, x + sw - b, y + sh - b, withOpacity(COL_BG, op));

        // Title bar
        g.fill(x + b, y + b, x + sw - b, y + b + th, withOpacity(COL_TITLE_BG, op));

        // Title text (centered)
        String titleStr = hudTitle(cfg);
        float tfw = font.width(titleStr) * trs;
        float tfx = x + b + (sw - 2 * b - tfw) / 2f;
        float tfy = y + b + (th - 8f * trs) / 2f;
        renderScaledText(g, font, titleStr, tfx, tfy, trs, COL_VALUE);

        // Separator below title
        int sepY = y + b + th;
        g.fill(x + b, sepY, x + sw - b, sepY + b, withOpacity(COL_BORDER, op));

        if (stats == null || stats.isEmpty()) return;

        int rowsTopY = sepY + b;
        int textX    = x + b + padLPx + iconSlotPx + iconGapPx;

        for (int i = 0; i < stats.size(); i++) {
            StatEntry entry = stats.get(i);
            int rowY = rowsTopY + i * rh;

            if (i % 2 == 1) g.fill(x + b, rowY, x + sw - b, rowY + rh, withOpacity(0x0AFFFFFF, op));

            // Icon (col1)
            ItemStack icon = getIcon(entry);
            if (!icon.isEmpty()) {
                int iconX = x + b + padLPx;
                int iconY = rowY + (rh - iconSlotPx) / 2;
                g.pose().pushMatrix();
                g.pose().translate(iconX, iconY);
                g.pose().scale(iconScale, iconScale);
                g.item(icon, 0, 0);
                g.pose().popMatrix();
            }

            float textY = rowY + (rh - 8f * trs) / 2f;

            // Label (col1; truncation is safety only; blank under Show None)
            String labelStr = truncate(font, StatEntry.displayLabel(entry, cfg.statNameMode), maxLabelPx, trs);
            if (!labelStr.isEmpty())
                renderScaledText(g, font, labelStr, textX, textY, trs, COL_LABEL);

            // Value (col2, right-aligned)
            int valW  = Math.round(font.width(valStrs[i]) * trs);
            float valX = x + sw - b - rightPadPx - valW;
            renderScaledText(g, font, valStrs[i], valX, textY, trs, valColors[i]);
        }
    }

    private static void renderScaledText(GuiGraphicsExtractor g, Font font, String text, float fx, float fy, float scale, int color) {
        g.pose().pushMatrix();
        g.pose().translate(fx, fy);
        g.pose().scale(scale, scale);
        g.text(font, text, 0, 0, color);
        g.pose().popMatrix();
    }

    /**
     * Width a label contributes to the label column. A blank label contributes nothing.
     * Without this, Show None would leave an empty labelPad-wide gutter propped open
     * between the icons and the numbers.
     */
    private static int labelColPx(Font font, String label, NixStatsConfig cfg, float trs) {
        if (label == null || label.isEmpty()) return 0;
        return Math.round((font.width(label) + cfg.labelPad) * trs);
    }

    private static String truncate(Font font, String label, int maxPx, float scale) {
        if (label == null) return "";
        int maxUnscaled = (int)(maxPx / scale);
        if (maxUnscaled <= 0) return "";
        if (font.width(label) <= maxUnscaled) return label;
        String t = label;
        while (!t.isEmpty() && font.width(t + "..") > maxUnscaled)
            t = t.substring(0, t.length() - 1);
        return t + "..";
    }

    /** Scale a color's alpha channel by op (0..1), leaving RGB intact. */
    private static int withOpacity(int argb, float op) {
        int a = Math.round(((argb >>> 24) & 0xFF) * op);
        return (a << 24) | (argb & 0xFFFFFF);
    }

    /**
     * The sidebar title, tagged "(Session)" while the session hotkey view is on and at least
     * one row follows it, so whoever is watching knows those numbers are this session's.
     */
    private static String hudTitle(NixStatsConfig cfg) {
        String title = cfg.sidebarTitle != null ? cfg.sidebarTitle : "nixStats";
        if (!cfg.sessionView || cfg.stats == null) return title;
        for (StatEntry e : cfg.stats)
            if (e.mode == null && e.supportsSession()) return title + " (Session)";
        return title;
    }

    /**
     * Where stat values come from: the client's copy, refreshed every syncInterval seconds by
     * the stats request in NixStatsClient. Singleplayer and servers work the same way.
     */
    static StatsCounter clientStats(Minecraft mc) {
        return mc.player != null ? mc.player.getStats() : null;
    }

    public static int readStatValue(StatEntry entry, Minecraft mc) {
        if (StatEntry.TYPE_PHANTOM.equals(entry.statType)) return NixStatsClient.getLastRemaining();
        // Advancements: 1/0 for a single advancement (drives the check-mark color), done-count for a total.
        if (StatEntry.TYPE_ADVANCEMENT.equals(entry.statType)) {
            AdvancementHolder h = Advancements.byId(mc, entry.targetId);
            return Advancements.isDone(Advancements.progress(mc, h)) ? 1 : 0;
        }
        if (StatEntry.TYPE_ADVANCEMENT_TOTAL.equals(entry.statType)) {
            return Advancements.total(mc, entry.targetId)[0];
        }
        StatsCounter stats = clientStats(mc);
        if (stats == null) return 0;
        boolean session = entry.showsSession(NixStatsConfig.get().sessionView);
        if (session) {
            if (!Session.ready()) return 0;     // stats haven't arrived since joining yet
            stats = Session.view(stats);
        }
        if (StatEntry.TYPE_TOTAL.equals(entry.statType))
            return total(stats, entry.targetId, (session ? "session:" : "") + entry.targetId);
        if (entry.targetId == null) return 0;
        if (!entry.isCombo()) return singleValue(stats, entry.statType, entry.targetId);
        // Combo: the members' own numbers added up.
        long sum = 0;
        for (String target : entry.allTargets()) sum += singleValue(stats, entry.statType, target);
        return (int) Math.min(Integer.MAX_VALUE, sum);
    }

    /** One block/item/mob/General stat's value for a single target id. */
    private static int singleValue(StatsCounter stats, String statType, String targetId) {
        Identifier loc = Identifier.tryParse(targetId);
        if (loc == null) return 0;
        try {
            return switch (statType) {
                case StatEntry.TYPE_BLOCK_MINED -> {
                    var opt = BuiltInRegistries.BLOCK.getOptional(loc);
                    yield opt.isPresent() ? stats.getValue(Stats.BLOCK_MINED.get(opt.get())) : 0;
                }
                case StatEntry.TYPE_ITEM_USED -> {
                    var opt = BuiltInRegistries.ITEM.getOptional(loc);
                    yield opt.isPresent() ? stats.getValue(Stats.ITEM_USED.get(opt.get())) : 0;
                }
                case StatEntry.TYPE_ITEM_CRAFTED -> {
                    var opt = BuiltInRegistries.ITEM.getOptional(loc);
                    yield opt.isPresent() ? stats.getValue(Stats.ITEM_CRAFTED.get(opt.get())) : 0;
                }
                case StatEntry.TYPE_ITEM_BROKEN -> {
                    var opt = BuiltInRegistries.ITEM.getOptional(loc);
                    yield opt.isPresent() ? stats.getValue(Stats.ITEM_BROKEN.get(opt.get())) : 0;
                }
                case StatEntry.TYPE_ITEM_PICKED_UP -> {
                    var opt = BuiltInRegistries.ITEM.getOptional(loc);
                    yield opt.isPresent() ? stats.getValue(Stats.ITEM_PICKED_UP.get(opt.get())) : 0;
                }
                case StatEntry.TYPE_ITEM_DROPPED -> {
                    var opt = BuiltInRegistries.ITEM.getOptional(loc);
                    yield opt.isPresent() ? stats.getValue(Stats.ITEM_DROPPED.get(opt.get())) : 0;
                }
                case StatEntry.TYPE_ENTITY_KILLED -> {
                    var opt = BuiltInRegistries.ENTITY_TYPE.getOptional(loc);
                    yield opt.isPresent() ? stats.getValue(Stats.ENTITY_KILLED.get(opt.get())) : 0;
                }
                case StatEntry.TYPE_ENTITY_KILLED_BY -> {
                    var opt = BuiltInRegistries.ENTITY_TYPE.getOptional(loc);
                    yield opt.isPresent() ? stats.getValue(Stats.ENTITY_KILLED_BY.get(opt.get())) : 0;
                }
                case StatEntry.TYPE_CUSTOM -> {
                    var opt = BuiltInRegistries.CUSTOM_STAT.getOptional(loc);
                    yield opt.isPresent() ? stats.getValue(Stats.CUSTOM.get(opt.get())) : 0;
                }
                default -> 0;
            };
        } catch (Exception e) {
            return 0;
        }
    }

    /** Last good value of each total, keyed by what it adds up (and whether it's the session one). */
    private static final Map<String, Integer> lastTotals = new HashMap<>();

    /**
     * A total made only from stats the server already sends (see {@link StatEntry#total}).
     * Iterating a stat type only visits stats that exist (things someone has a number for, or
     * the HUD has looked up), so it stays cheap. In singleplayer the integrated server can add
     * a stat mid-loop; on that rare clash keep the last total.
     */
    private static int total(StatsCounter stats, String what, String cacheKey) {
        if (what == null) return 0;
        try {
            long sum = switch (what) {
                case StatEntry.TOTAL_MINED        -> sum(stats, Stats.BLOCK_MINED);
                case StatEntry.TOTAL_USED         -> sum(stats, Stats.ITEM_USED);
                case StatEntry.TOTAL_CRAFTED      -> sum(stats, Stats.ITEM_CRAFTED);
                case StatEntry.TOTAL_BROKEN       -> sum(stats, Stats.ITEM_BROKEN);
                case StatEntry.TOTAL_PICKED_UP    -> sum(stats, Stats.ITEM_PICKED_UP);
                case StatEntry.TOTAL_DROPPED      -> sum(stats, Stats.ITEM_DROPPED);
                case StatEntry.TOTAL_KILLED_BY    -> mobDeaths(stats);
                case StatEntry.TOTAL_KILLED_BY_PLAYERS -> playerDeaths(stats);
                case StatEntry.TOTAL_DISTANCE     -> {
                    long cm = 0;
                    for (Stat<Identifier> s : Stats.CUSTOM)
                        if (s.getValue().getPath().endsWith("_one_cm")) cm += stats.getValue(s);
                    yield cm;
                }
                // Every death counts in Deaths; only those with a killer also count in Killed By.
                case StatEntry.TOTAL_OTHER_DEATHS -> Math.max(0,
                        stats.getValue(Stats.CUSTOM.get(Stats.DEATHS)) - sum(stats, Stats.ENTITY_KILLED_BY));
                case StatEntry.TOTAL_KD_PVE -> ratio100(stats.getValue(Stats.CUSTOM.get(Stats.MOB_KILLS)), mobDeaths(stats));
                case StatEntry.TOTAL_KD_PVP -> ratio100(stats.getValue(Stats.CUSTOM.get(Stats.PLAYER_KILLS)), playerDeaths(stats));
                // Overall: every kill against every death, killer or not. A player trapped and
                // lava-bucketed without a hit first dies with no killer credited, so the deaths
                // a PVP/PVE split can't place still count here.
                case StatEntry.TOTAL_KD_ALL -> ratio100(
                        (long) stats.getValue(Stats.CUSTOM.get(Stats.MOB_KILLS)) + stats.getValue(Stats.CUSTOM.get(Stats.PLAYER_KILLS)),
                        stats.getValue(Stats.CUSTOM.get(Stats.DEATHS)));
                default -> 0;
            };
            lastTotals.put(cacheKey, (int) Math.min(Integer.MAX_VALUE, sum));
        } catch (RuntimeException e) {
            // ConcurrentModificationException from the server thread: keep the previous value
        }
        return lastTotals.getOrDefault(cacheKey, 0);
    }

    /** Deaths a player was credited with. Vanilla counts these under Killed By: Player. */
    private static long playerDeaths(StatsCounter stats) {
        return stats.getValue(Stats.ENTITY_KILLED_BY.get(EntityTypes.PLAYER));
    }

    /** Deaths credited to any killer except a player. */
    private static long mobDeaths(StatsCounter stats) {
        return Math.max(0, sum(stats, Stats.ENTITY_KILLED_BY) - playerDeaths(stats));
    }

    /** kills / deaths x100, rounded. With no deaths yet the ratio is the kill count, as K/D usually reads. */
    private static long ratio100(long kills, long deaths) {
        return Math.round(kills * 100.0 / Math.max(1, deaths));
    }

    private static long sum(StatsCounter stats, StatType<?> type) {
        long sum = 0;
        for (Stat<?> s : type) sum += stats.getValue(s);
        return sum;
    }

    public static String formatValue(StatEntry entry, int raw) {
        // Phantom timer is the mod's own countdown; keep the mm:ss display.
        if (StatEntry.TYPE_PHANTOM.equals(entry.statType)) {
            if (raw <= 0) return "0:00";
            int secs = raw / 20;
            return String.format("%d:%02d", secs / 60, secs % 60);
        }
        // Individual advancement: use Minecraft's own progress text ("12/50"), a check mark when done.
        // This matches the vanilla advancements screen exactly.
        if (StatEntry.TYPE_ADVANCEMENT.equals(entry.statType)) {
            Minecraft mc = Minecraft.getInstance();
            AdvancementProgress p = Advancements.progress(mc, Advancements.byId(mc, entry.targetId));
            if (p == null) return "—";          // shown until the advancement has synced
            if (p.isDone()) return "✓";
            Component t = p.getProgressText();
            if (t != null) {
                String s = t.getString();
                if (!s.isEmpty()) return s;          // e.g. "12/50" for multi-criteria
            }
            return "✗";                          // ✗
        }
        // Advancement total (grand or per-namespace): done/total.
        if (StatEntry.TYPE_ADVANCEMENT_TOTAL.equals(entry.statType)) {
            int[] dt = Advancements.total(Minecraft.getInstance(), entry.targetId);
            return dt[0] + "/" + dt[1];
        }
        // Totals: distance reads like the vanilla distance stats (cm -> m/km), the rest are counts.
        if (StatEntry.TYPE_TOTAL.equals(entry.statType) && StatEntry.isRatio(entry.targetId))
            return String.format(java.util.Locale.ROOT, "%.2f", raw / 100.0);   // K/D, e.g. 3.25
        if (StatEntry.TYPE_TOTAL.equals(entry.statType))
            return (StatEntry.TOTAL_DISTANCE.equals(entry.targetId) ? StatFormatter.DISTANCE : StatFormatter.DEFAULT)
                    .format(raw);
        // Everything else: delegate to Minecraft's own formatter for that stat, so counts,
        // distance, time and damage all render exactly like the vanilla stats screen.
        Stat<?> stat = resolveStat(entry);
        return stat != null ? stat.format(raw) : String.valueOf(raw);
    }

    /**
     * Value as it should appear in the HUD: {@link #formatValue}, optionally shortened.
     *
     * Abbreviation only ever applies where the displayed number is the raw count, so
     * distances (1.23 km), times, the phantom clock, advancement progress and
     * tenths-formatted damage all keep the format Minecraft gave them. See
     * {@link #isPlainCount}.
     */
    public static String displayValue(StatEntry entry, int raw, boolean abbreviate) {
        String formatted = formatValue(entry, raw);
        if (!abbreviate || !isPlainCount(formatted, raw)) return formatted;
        return abbreviateCount(raw);
    }

    /**
     * Whether formatted is just raw with grouping separators, the only
     * case where shortening the raw int is truthful.
     *
     * The '.' test is what keeps damage stats honest: those use Minecraft's
     * divide-by-ten formatter, so a raw 12345 displays as 1,234.5. Its digits
     * match the raw value, but abbreviating the raw int would print 12.3K for a
     * number that actually reads 1,234.5.
     */
    private static boolean isPlainCount(String formatted, int raw) {
        if (formatted.indexOf('.') >= 0) return false;
        return formatted.replaceAll("[^0-9]", "").equals(Integer.toString(raw));
    }

    /**
     * 1,500 becomes 1.5K, 2,300,000 becomes 2.3M. Truncates rather than rounds, so a
     * counter never reads higher than the number actually is: 999,999 shows 999.9K,
     * not 1M. Locale-independent so the decimal never becomes a comma.
     */
    private static String abbreviateCount(int raw) {
        if (raw < 1_000)         return Integer.toString(raw);
        if (raw < 1_000_000)     return trimTenths(raw / 1_000d)     + "K";
        if (raw < 1_000_000_000) return trimTenths(raw / 1_000_000d) + "M";
        return trimTenths(raw / 1_000_000_000d) + "B";
    }

    private static String trimTenths(double v) {
        String s = String.format(java.util.Locale.ROOT, "%.1f", Math.floor(v * 10) / 10);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    /** Resolve the underlying Minecraft {@link Stat} for a tracked entry (null if unresolvable). */
    private static Stat<?> resolveStat(StatEntry entry) {
        if (entry.targetId == null) return null;
        Identifier loc = Identifier.tryParse(entry.targetId);
        if (loc == null) return null;
        try {
            return switch (entry.statType) {
                case StatEntry.TYPE_BLOCK_MINED      -> BuiltInRegistries.BLOCK.getOptional(loc).map(x -> (Stat<?>) Stats.BLOCK_MINED.get(x)).orElse(null);
                case StatEntry.TYPE_ITEM_USED        -> BuiltInRegistries.ITEM.getOptional(loc).map(x -> (Stat<?>) Stats.ITEM_USED.get(x)).orElse(null);
                case StatEntry.TYPE_ITEM_CRAFTED     -> BuiltInRegistries.ITEM.getOptional(loc).map(x -> (Stat<?>) Stats.ITEM_CRAFTED.get(x)).orElse(null);
                case StatEntry.TYPE_ITEM_BROKEN      -> BuiltInRegistries.ITEM.getOptional(loc).map(x -> (Stat<?>) Stats.ITEM_BROKEN.get(x)).orElse(null);
                case StatEntry.TYPE_ITEM_PICKED_UP   -> BuiltInRegistries.ITEM.getOptional(loc).map(x -> (Stat<?>) Stats.ITEM_PICKED_UP.get(x)).orElse(null);
                case StatEntry.TYPE_ITEM_DROPPED     -> BuiltInRegistries.ITEM.getOptional(loc).map(x -> (Stat<?>) Stats.ITEM_DROPPED.get(x)).orElse(null);
                case StatEntry.TYPE_ENTITY_KILLED    -> BuiltInRegistries.ENTITY_TYPE.getOptional(loc).map(x -> (Stat<?>) Stats.ENTITY_KILLED.get(x)).orElse(null);
                case StatEntry.TYPE_ENTITY_KILLED_BY -> BuiltInRegistries.ENTITY_TYPE.getOptional(loc).map(x -> (Stat<?>) Stats.ENTITY_KILLED_BY.get(x)).orElse(null);
                case StatEntry.TYPE_CUSTOM           -> BuiltInRegistries.CUSTOM_STAT.getOptional(loc).map(x -> (Stat<?>) Stats.CUSTOM.get(x)).orElse(null);
                default -> null;
            };
        } catch (Exception e) {
            return null;
        }
    }

    public static int getValueColor(StatEntry entry, int raw, NixStatsConfig cfg) {
        if (StatEntry.TYPE_ADVANCEMENT.equals(entry.statType)) return raw >= 1 ? 0xFF55FF55 : COL_VALUE;
        if (!StatEntry.TYPE_PHANTOM.equals(entry.statType)) return COL_VALUE;
        float fraction = Math.min(1f, (float) raw / NixStatsClient.PHANTOM_THRESHOLD);
        if (fraction > cfg.thresholdWarning)  return cfg.colorRested;
        if (fraction > cfg.thresholdCritical) return cfg.colorWarning;
        return cfg.colorCritical;
    }

    public static ItemStack getIcon(StatEntry entry) {
        // Combo: show each member's icon in turn, one per second (20 ticks). Wall-clock time
        // rather than game ticks, so it keeps cycling in the config screen and while paused.
        if (entry.isCombo()) {
            List<String> targets = entry.allTargets();
            String shown = targets.get((int) ((System.currentTimeMillis() / 1000) % targets.size()));
            return getIcon(new StatEntry(entry.statType, shown, entry.label));
        }
        if (StatEntry.TYPE_PHANTOM.equals(entry.statType)) return new ItemStack(Items.PHANTOM_MEMBRANE);
        if (StatEntry.TYPE_TOTAL.equals(entry.statType)) return totalIcon(entry.targetId);
        if (StatEntry.TYPE_ADVANCEMENT.equals(entry.statType)) {
            Minecraft mc = Minecraft.getInstance();
            AdvancementHolder h = Advancements.byId(mc, entry.targetId);
            if (h != null && h.value().display().isPresent())
                return Advancements.icon(h.value().display().get());
            return new ItemStack(Items.PAPER);
        }
        if (StatEntry.TYPE_ADVANCEMENT_TOTAL.equals(entry.statType)) {
            if (entry.targetId == null || entry.targetId.isEmpty())
                return new ItemStack(Items.NETHER_STAR);
            ItemStack root = Advancements.namespaceRootIcon(Minecraft.getInstance(), entry.targetId);
            return root.isEmpty() ? new ItemStack(Items.NETHER_STAR) : root;
        }
        if (StatEntry.TYPE_ENTITY_KILLED.equals(entry.statType) || StatEntry.TYPE_ENTITY_KILLED_BY.equals(entry.statType))
            return resolveSpawnEgg(entry.targetId);
        if (StatEntry.TYPE_CUSTOM.equals(entry.statType)) return new ItemStack(Items.PAPER);
        return resolveItem(entry.targetId);
    }

    private static ItemStack totalIcon(String what) {
        if (what == null) return new ItemStack(Items.PAPER);
        return new ItemStack(switch (what) {
            case StatEntry.TOTAL_MINED        -> Items.DIAMOND_PICKAXE;
            case StatEntry.TOTAL_USED         -> Items.GRASS_BLOCK;
            case StatEntry.TOTAL_CRAFTED      -> Items.CRAFTING_TABLE;
            case StatEntry.TOTAL_BROKEN       -> Items.DAMAGED_ANVIL;
            case StatEntry.TOTAL_PICKED_UP    -> Items.HOPPER;
            case StatEntry.TOTAL_DROPPED      -> Items.DROPPER;
            case StatEntry.TOTAL_KILLED_BY    -> Items.ZOMBIE_HEAD;
            case StatEntry.TOTAL_KILLED_BY_PLAYERS -> Items.PLAYER_HEAD;
            case StatEntry.TOTAL_KD_PVE       -> Items.IRON_SWORD;
            case StatEntry.TOTAL_KD_PVP       -> Items.DIAMOND_SWORD;
            case StatEntry.TOTAL_KD_ALL       -> Items.NETHERITE_SWORD;
            case StatEntry.TOTAL_DISTANCE     -> Items.LEATHER_BOOTS;
            case StatEntry.TOTAL_OTHER_DEATHS -> Items.LAVA_BUCKET;
            default                           -> Items.PAPER;
        });
    }

    private static ItemStack resolveItem(String id) {
        if (id == null || id.isEmpty()) return ItemStack.EMPTY;
        Identifier loc = Identifier.tryParse(id);
        if (loc == null) return ItemStack.EMPTY;
        return BuiltInRegistries.ITEM.getOptional(loc)
                .filter(i -> i != Items.AIR)
                .map(ItemStack::new)
                .orElse(ItemStack.EMPTY);
    }

    private static ItemStack resolveSpawnEgg(String entityId) {
        if (entityId == null) return new ItemStack(Items.SKELETON_SKULL);
        Identifier id = Identifier.tryParse(entityId);
        if (id != null) {
            Identifier eggId = Identifier.fromNamespaceAndPath(id.getNamespace(), id.getPath() + "_spawn_egg");
            var opt = BuiltInRegistries.ITEM.getOptional(eggId);
            if (opt.isPresent() && opt.get() != Items.AIR) return new ItemStack(opt.get());
        }
        return new ItemStack(Items.SKELETON_SKULL);
    }

    public static void renderHud(GuiGraphicsExtractor ext) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        NixStatsConfig cfg = NixStatsConfig.get();
        if (cfg.hudHidden) return;
        if (cfg.stats == null || cfg.stats.isEmpty()) return;

        float scale = cfg.scale;
        int sw = computeFrameWPx(cfg, mc.font, mc, scale);
        int sh = Math.round(frameH(cfg) * scale);

        int x = cfg.posX < 0 ? ext.guiWidth() - sw - 4 : cfg.posX;
        int y = cfg.posY < 0 ? 4 : cfg.posY;

        // Pull the frame back on screen if any part hangs off (smaller window, bigger GUI scale,
        // more rows). Draw-time only: the saved spot is kept for when there's room again.
        // A frame bigger than the screen pins to the top-left.
        x = Math.max(0, Math.min(ext.guiWidth()  - sw, x));
        y = Math.max(0, Math.min(ext.guiHeight() - sh, y));

        StatSidebar.render(ext, x, y, scale, cfg);
    }
}
