package net.lunix.nixstats;

import java.util.ArrayList;
import java.util.List;

public class StatEntry {

    // Stat types: the statType values written to the config.
    public static final String TYPE_PHANTOM           = "phantom";
    public static final String TYPE_TOTAL             = "total";              // targetId is one of the TOTAL_* keys
    public static final String TYPE_BLOCK_MINED       = "block_mined";
    public static final String TYPE_ITEM_USED         = "item_used";
    public static final String TYPE_ITEM_CRAFTED      = "item_crafted";
    public static final String TYPE_ITEM_BROKEN       = "item_broken";
    public static final String TYPE_ITEM_PICKED_UP    = "item_picked_up";
    public static final String TYPE_ITEM_DROPPED      = "item_dropped";
    public static final String TYPE_ENTITY_KILLED     = "entity_killed";
    public static final String TYPE_ENTITY_KILLED_BY  = "entity_killed_by";
    public static final String TYPE_CUSTOM            = "custom";             // a General stat
    public static final String TYPE_ADVANCEMENT       = "advancement";        // one advancement, done or not
    public static final String TYPE_ADVANCEMENT_TOTAL = "advancement_total";  // targetId: a namespace, or null for all

    // What a "total" entry works out. The first six sum that stat over every block/item, so
    // they share their stat type's key; the rest are worked out as noted. The three death
    // totals split Deaths exactly: by mobs + by players + non-mob = Deaths.
    public static final String TOTAL_MINED        = TYPE_BLOCK_MINED;
    public static final String TOTAL_USED         = TYPE_ITEM_USED;
    public static final String TOTAL_CRAFTED      = TYPE_ITEM_CRAFTED;
    public static final String TOTAL_BROKEN       = TYPE_ITEM_BROKEN;
    public static final String TOTAL_PICKED_UP    = TYPE_ITEM_PICKED_UP;
    public static final String TOTAL_DROPPED      = TYPE_ITEM_DROPPED;
    public static final String TOTAL_KILLED_BY    = TYPE_ENTITY_KILLED_BY; // Killed By, every mob except players
    public static final String TOTAL_KILLED_BY_PLAYERS = "killed_by_players"; // Killed By: Player
    public static final String TOTAL_OTHER_DEATHS = "other_deaths";      // Deaths with no killer: Deaths minus all Killed By
    public static final String TOTAL_DISTANCE     = "distance";          // every "..._one_cm" General stat
    public static final String TOTAL_KD_PVE       = "kd_pve";            // Mob Kills / deaths to mobs
    public static final String TOTAL_KD_PVP       = "kd_pvp";            // Player Kills / deaths to players
    public static final String TOTAL_KD_ALL       = "kd_all";            // all kills / all Deaths, including non-mob

    // Values of mode.
    public static final String MODE_TOTAL   = "total";
    public static final String MODE_SESSION = "session";

    public String statType = TYPE_PHANTOM;
    public String targetId = null;   // registry ID or custom stat ID; null for phantom
    public String label    = "Phantom";
    // Combo tracker: more targets of the same stat type, added up with targetId. Null (and
    // absent from the saved config) for a plain one-target entry.
    public List<String> comboTargets = null;
    // Name the player gave this row with the pencil button; null = use the automatic label.
    public String customName = null;
    // Total or session: null follows the session hotkey; MODE_TOTAL / MODE_SESSION pin the row.
    public String mode = null;

    public StatEntry() {}

    public StatEntry(String statType, String targetId, String label) {
        this.statType = statType;
        this.targetId = targetId;
        this.label    = label;
    }

    public static StatEntry phantom() {
        return new StatEntry(TYPE_PHANTOM, null, "Phantom");
    }

    /**
     * A total built from stats the server already sends, so nothing new is counted or saved.
     * Returns null for an unknown key.
     */
    public static StatEntry total(String what) {
        String label = switch (what) {
            case TOTAL_MINED        -> "Mined (total)";
            case TOTAL_USED         -> "Used (total)";
            case TOTAL_CRAFTED      -> "Crafted (total)";
            case TOTAL_BROKEN       -> "Broken (total)";
            case TOTAL_PICKED_UP    -> "Picked Up (total)";
            case TOTAL_DROPPED      -> "Dropped (total)";
            case TOTAL_KILLED_BY    -> "Killed By Mobs (total)";
            case TOTAL_KILLED_BY_PLAYERS -> "Killed By Players (total)";
            case TOTAL_KD_PVE       -> "PVE K/D";
            case TOTAL_KD_PVP       -> "PVP K/D";
            case TOTAL_KD_ALL       -> "Overall K/D";
            case TOTAL_DISTANCE     -> "Distance (total)";
            case TOTAL_OTHER_DEATHS -> "Non-Mob Deaths";
            default                 -> null;
        };
        return label == null ? null : new StatEntry(TYPE_TOTAL, what, label);
    }

    public StatEntry copy() {
        StatEntry c = new StatEntry(statType, targetId, label);
        if (comboTargets != null) c.comboTargets = new ArrayList<>(comboTargets);
        c.customName = customName;
        c.mode       = mode;
        return c;
    }

    public boolean isCombo() {
        return comboTargets != null && !comboTargets.isEmpty();
    }

    /** targetId followed by the combo targets: everything this entry adds up. */
    public List<String> allTargets() {
        List<String> all = new ArrayList<>();
        if (targetId != null) all.add(targetId);
        if (comboTargets != null) all.addAll(comboTargets);
        return all;
    }

    /** The automatic label, with a "+N" for the extra combo members so a combo reads differently from its first member. */
    public String autoLabel() {
        return isCombo() ? label + " +" + comboTargets.size() : label;
    }

    /** The player's own name for this row if it has one, otherwise the automatic label. */
    public String fullLabel() {
        return hasCustomName() ? customName : autoLabel();
    }

    public boolean hasCustomName() {
        return customName != null && !customName.isEmpty();
    }

    /** K/D entries hold their ratio x100 so it fits the int value every stat uses. */
    public static boolean isRatio(String what) {
        return TOTAL_KD_PVE.equals(what) || TOTAL_KD_PVP.equals(what) || TOTAL_KD_ALL.equals(what);
    }

    /**
     * Whether a General stat is a time (Play Time, Time Since Last Death, and so on). Each one
     * is its own clock, so adding two together means nothing: they can't be combined.
     */
    public static boolean isTimeStat(String customId) {
        String path = path(customId);
        return path.endsWith("_time") || path.startsWith("time_");
    }

    /** Whether a General stat is a distance (Walk One Cm, Fly One Cm, and so on). */
    public static boolean isDistanceStat(String customId) {
        return path(customId).endsWith("_one_cm");
    }

    /**
     * Whether a General stat is one of the "Time Since ..." clocks. They reset on their own
     * instead of counting up, so they have no session value.
     */
    public static boolean isTimeSince(String customId) {
        return path(customId).startsWith("time_since_");
    }

    /** The part of an id after the namespace ("minecraft:play_time" gives "play_time"). */
    private static String path(String id) {
        return id == null ? "" : id.substring(id.indexOf(':') + 1);
    }

    /**
     * Whether "this session" means anything for this row. The phantom timer and the
     * time-since-death/rest stats reset on their own rather than count up, and advancements
     * are done-or-not, so those always show as they are.
     */
    public boolean supportsSession() {
        switch (statType) {
            case TYPE_PHANTOM, TYPE_ADVANCEMENT, TYPE_ADVANCEMENT_TOTAL -> { return false; }
            case TYPE_CUSTOM -> {
                for (String t : allTargets())
                    if (isTimeSince(t)) return false;
                return true;
            }
            default -> { return true; }
        }
    }

    /** Whether this row shows its session value, given whether the hotkey view is on Session. */
    public boolean showsSession(boolean sessionView) {
        if (!supportsSession()) return false;
        if (MODE_SESSION.equals(mode)) return true;
        if (MODE_TOTAL.equals(mode))   return false;
        return sessionView;
    }

    /**
     * Whether more targets can be added to this entry. Only types with a per-block/item/mob or
     * per-General-stat target qualify; totals, advancements, the phantom timer and time
     * stats don't.
     */
    public static boolean canCombine(StatEntry entry) {
        if (entry == null || entry.targetId == null) return false;
        return switch (entry.statType) {
            case TYPE_BLOCK_MINED, TYPE_ITEM_USED, TYPE_ITEM_CRAFTED, TYPE_ITEM_BROKEN,
                 TYPE_ITEM_PICKED_UP, TYPE_ITEM_DROPPED, TYPE_ENTITY_KILLED,
                 TYPE_ENTITY_KILLED_BY -> true;
            case TYPE_CUSTOM -> !isTimeStat(entry.targetId);
            default -> false;
        };
    }

    /**
     * The action half of a "<name> <action>" label, or null for stat types that don't
     * have one. Only the types listed here draw an icon that identifies their subject
     * on its own, so only they can afford to lose the name.
     */
    private static String actionOnlyLabel(String statType) {
        if (statType == null) return null;
        return switch (statType) {
            case TYPE_BLOCK_MINED      -> "Mined";
            case TYPE_ITEM_USED        -> "Used";
            case TYPE_ITEM_CRAFTED     -> "Crafted";
            case TYPE_ITEM_BROKEN      -> "Broken";
            case TYPE_ITEM_PICKED_UP   -> "Picked Up";
            case TYPE_ITEM_DROPPED     -> "Dropped";
            case TYPE_ENTITY_KILLED    -> "Killed";
            case TYPE_ENTITY_KILLED_BY -> "Killed By";
            default                    -> null;
        };
    }

    /**
     * Label as it should appear in the HUD. Away from {@link StatNameMode#NAMES},
     * item/block/mob rows shed their name (down to the action alone, or to nothing)
     * and lean on the icon for identity. Under NONE the same subject listed under
     * several categories becomes indistinguishable; that ambiguity is by design.
     *
     * Everything else keeps its full label in every mode: General stats all share one
     * generic page icon, and for advancements and the phantom timer the name is the
     * meaning, so a bare icon would say nothing.
     */
    public static String displayLabel(StatEntry entry, StatNameMode mode) {
        if (entry == null) return "";
        // A name the player typed is shown in every mode: they chose it on purpose.
        if (entry.hasCustomName()) return entry.customName;
        if (mode == null || mode == StatNameMode.NAMES) return entry.fullLabel();
        String action = actionOnlyLabel(entry.statType);
        if (action == null) return entry.fullLabel();    // no icon-carried identity to fall back on
        return mode == StatNameMode.NONE ? "" : action;
    }
}
