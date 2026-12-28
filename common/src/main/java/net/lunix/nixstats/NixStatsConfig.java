package net.lunix.nixstats;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class NixStatsConfig {

    private static final Gson              GSON      = new GsonBuilder().setPrettyPrinting().create();
    private static final Logger            LOGGER    = LoggerFactory.getLogger("nixStats");
    private static final DateTimeFormatter BAD_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private static Path           configPath;   // <config dir>/nixstats.json, set by init()
    private static NixStatsConfig instance;

    /** Set by the loader entrypoint (Fabric/NeoForge) before load()/save() are used. */
    public static void init(Path configDir) {
        configPath = configDir.resolve("nixstats.json");
    }

    // HUD position (-1 = auto, top-right corner)
    public int posX = -1;
    public int posY = -1;

    // Scale: 0.1 (min) to 3.0 (max)
    public float scale = 1.0f;

    // Text scale relative to HUD scale: 0.5 to 2.0
    public float textScale = 1.0f;

    // Per-column widths (0 to 20 base units each). The columns stay auto-fit to their
    // content; these tune the breathing room around it.
    //   iconGap:  gap between the row icon and the label      (was the fixed ICON_GAP = 3)
    //   labelPad: padding added to the widest label's width
    //   valuePad: padding added to the widest value's width
    public int iconGap  = 3;
    public int labelPad = 2;
    public int valuePad = 2;

    // Width the middle (label) column takes when no row populates it, i.e. every row
    // is a type that sheds its name and the mode is Show None. Default 0 so the column
    // vanishes and the icons sit right against the numbers. As soon as one row does keep
    // a label (a Phantom or advancement row, say), the column auto-fits that instead and
    // this is ignored.
    public int emptyLabelWidth = 0;

    // Shorten large plain counts to 1.5K / 2.3M / 1.1B so the value column stays narrow.
    // Only applies where the displayed number is the raw count. Distances, times, the
    // phantom clock, advancement progress and tenths-formatted damage keep their own format.
    public boolean abbreviateValues = false;

    // Pre-1.4.2's single knob, which padded the label and value columns together. Kept
    // only to seed the three above on first load; boxed so Gson leaves it null when
    // absent, and nulled after migrating so it drops out of the file on the next save.
    @Deprecated
    private Integer colPad;

    // Sidebar title text
    public String sidebarTitle = "nixStats";

    // Phantom timer colors (ARGB)
    public int colorRested   = 0xFF55FF55;
    public int colorWarning  = 0xFFFFFF55;
    public int colorCritical = 0xFFFF5555;

    // Fraction of PHANTOM_THRESHOLD remaining at which state switches
    public float thresholdWarning  = 0.5f;
    public float thresholdCritical = 0.2f;

    // How often stats are requested, in seconds (1 to 60), singleplayer and servers alike
    public int syncInterval = 5;

    // HUD background/frame opacity, 0.00 to 1.00 (1.0 = fully opaque; text & icons stay opaque)
    public float hudOpacity = 1.0f;

    // Whether the HUD is hidden (toggled by the show/hide keybind)
    public boolean hudHidden = false;

    // Whether rows that follow the session hotkey show this session's numbers (true) or
    // all-time totals (false). Toggled by the session keybind; rows can also pin either one.
    public boolean sessionView = false;

    // How much of each HUD row's label to draw: the full name, the action alone, or
    // nothing at all. The row icon still identifies the subject, and the frame narrows
    // to suit. Display only: tracked stats and their stored labels are untouched.
    public StatNameMode statNameMode = StatNameMode.NAMES;

    // 1.4.1's two-state flag, kept only so an existing config migrates on first load.
    // Boxed so Gson leaves it null when absent; nulled out after migrating, and Gson
    // omits nulls, so it drops out of the file on the next save.
    @Deprecated
    private Boolean hideStatNames;

    // Tracked stats displayed in the sidebar (in order)
    public List<StatEntry> stats = new ArrayList<>();

    public static NixStatsConfig get() {
        if (instance == null) load();
        return instance;
    }

    public static void load() {
        if (Files.exists(configPath)) {
            try (Reader r = Files.newBufferedReader(configPath)) {
                instance = GSON.fromJson(r, NixStatsConfig.class);
                if (instance == null)              instance = defaultConfig();
                if (instance.stats == null)        instance.stats = new ArrayList<>();
                instance.stats.removeIf(Objects::isNull);   // a stray comma in the list reads as a null row
                if (instance.sidebarTitle == null) instance.sidebarTitle = "nixStats";
                instance.migrateColumnPads();
                instance.migrateStatNameMode();
                instance.clampValues();
                if (instance.stats.isEmpty())      instance.stats.add(StatEntry.phantom());
            } catch (Exception e) {
                // Keep the unreadable file instead of saving defaults over it. Each failure gets
                // its own timestamped name, so a second one never overwrites the first.
                Path bad = configPath.resolveSibling(
                        "nixstats.json." + LocalDateTime.now().format(BAD_STAMP) + ".bad");
                try {
                    Files.move(configPath, bad);
                    LOGGER.warn("Could not read {}, moved it to {} and loaded defaults", configPath, bad.getFileName(), e);
                } catch (Exception moveErr) {
                    LOGGER.warn("Could not read {} or move it aside; loading defaults", configPath, e);
                }
                instance = defaultConfig();
            }
        } else {
            instance = defaultConfig();
        }
        save();
    }

    /**
     * Seed the column pads from a pre-1.4.2 config.
     *
     * A pre-1.4.2 config carries only colPad, which padded the label and value
     * columns together. Seeding both from it leaves every existing HUD exactly the width
     * it was. iconGap has no old counterpart, so it keeps its default of 3, the
     * value that used to be hard-coded as StatSidebar.ICON_GAP.
     */
    @SuppressWarnings("deprecation")
    private void migrateColumnPads() {
        if (colPad != null) {
            labelPad = colPad;
            valuePad = colPad;
            colPad   = null;
        }
    }

    /**
     * Pull every number back into the range the config screen allows, so a hand-edited
     * file can't break the HUD. The screen's spinners use the same limits.
     */
    private void clampValues() {
        scale             = clamp(scale,      0.1f, 3.0f);
        textScale         = clamp(textScale,  0.5f, 2.0f);
        iconGap           = clamp(iconGap,         0, 20);
        labelPad          = clamp(labelPad,        0, 20);
        valuePad          = clamp(valuePad,        0, 20);
        emptyLabelWidth   = clamp(emptyLabelWidth, 0, 20);
        syncInterval      = clamp(syncInterval,    1, 60);
        thresholdWarning  = clamp(thresholdWarning,  0f, 1f);
        thresholdCritical = clamp(thresholdCritical, 0f, 1f);
        hudOpacity        = clamp(hudOpacity,        0f, 1f);
    }

    private static int   clamp(int v,   int lo,   int hi)   { return Math.max(lo, Math.min(hi, v)); }
    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    /**
     * Settle {@link #statNameMode} after a load.
     *
     * 1.4.1 never wrote a mode, so a file still carrying the old boolean predates the
     * field entirely and that boolean is authoritative: true meant "action only",
     * which is now {@link StatNameMode#ABBREV}. Keying off the flag rather than off a null
     * mode matters because Gson runs the field initialiser, so an absent mode arrives as
     * NAMES rather than null. Gson does yield null for an unrecognised enum name, hence
     * the second guard.
     */
    @SuppressWarnings("deprecation")
    private void migrateStatNameMode() {
        if (hideStatNames != null) {
            statNameMode  = Boolean.TRUE.equals(hideStatNames) ? StatNameMode.ABBREV : StatNameMode.NAMES;
            hideStatNames = null;
        }
        if (statNameMode == null) statNameMode = StatNameMode.NAMES;
    }

    private static NixStatsConfig defaultConfig() {
        NixStatsConfig c = new NixStatsConfig();
        c.stats.add(StatEntry.phantom());
        return c;
    }

    /**
     * Write the config. It goes to a temp file first, then replaces nixstats.json in one
     * step, so a crash mid-write leaves the old file whole instead of a half-written one.
     */
    public static void save() {
        Path tmp = configPath.resolveSibling("nixstats.json.tmp");
        try {
            Files.createDirectories(configPath.getParent());
            try (Writer w = Files.newBufferedWriter(tmp)) {
                GSON.toJson(instance, w);
            }
            try {
                Files.move(tmp, configPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, configPath, StandardCopyOption.REPLACE_EXISTING);   // some filesystems can't; still better than writing in place
            }
        } catch (Exception e) {
            LOGGER.warn("Could not save {}", configPath, e);
        }
    }
}
