package net.lunix.nixstats.screen;

import net.lunix.nixstats.Advancements;
import net.lunix.nixstats.StatEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.display.SlotDisplay;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The stat picker, as the left pane of the config screen. Cycle the categories with the
 * arrows, search, and click a stat to add it to the list on the right.
 *
 * <p>Combo mode, started from a row's "+" button: the pane locks to that row's category and
 * each click adds or removes a member of the row, until Done.
 *
 * <p>The pane isn't a widget. The config screen lays it out in {@link #init}, adds the
 * pane's buttons and search box as its own widgets, and passes on drawing, clicks and
 * scrolling. Everything is in the screen's layout coordinates.
 */
final class StatPickerPane {

    private static final int MIN_COLS   = 9;
    private static final int CELL_SIZE  = 18;
    private static final int CAT_BAR_H  = 20;
    private static final int TEXT_ROW_H = 13;
    private static final int ADV_INDENT = 10;   // indent of advancements under a namespace header

    /** Narrowest the pane goes: the 9-column grid, its scrollbar, and a little padding. Wider panes get more columns. */
    static final int WIDTH = MIN_COLS * CELL_SIZE + 16;

    // Internal type keys — General sub-types use "general_*" here but store "custom" in StatEntry
    private static final String[] STAT_TYPES = {
        "phantom",
        "general_counts", "general_distances", "general_time",
        "block_mined", "item_used", "item_crafted",
        "item_broken", "item_picked_up", "item_dropped",
        "entity_killed", "entity_killed_by",
        "advancement_individual"
    };
    private static final String[] CAT_LABELS = {
        "Special",
        "General: Counts", "General: Distances", "General: Time",
        "Items: Mined", "Items: Used", "Items: Crafted",
        "Items: Broken", "Items: Picked Up", "Items: Dropped",
        "Mobs: Killed", "Mobs: Killed By",
        "Advancements"
    };

    // Stat type helpers
    static boolean isTimeStat(String id) {
        String path = stripNamespace(id);
        return path.endsWith("_time") || path.startsWith("time_");
    }
    static boolean isDistanceStat(String id) {
        return stripNamespace(id).endsWith("_one_cm");
    }
    static boolean isCountStat(String id) {
        return !isTimeStat(id) && !isDistanceStat(id);
    }
    private static String stripNamespace(String id) {
        int colon = id.indexOf(':');
        return colon >= 0 ? id.substring(colon + 1) : id;
    }

    // Lazily built from the registry so all stats appear regardless of MC version
    private static String[][] cachedCounts    = null;
    private static String[][] cachedDistances = null;
    private static String[][] cachedTime      = null;

    private static String[][] buildCustomStats(String category) {
        List<String[]> result = new ArrayList<>();
        BuiltInRegistries.CUSTOM_STAT.stream().forEach(rl -> {
            String id = rl.toString();
            boolean include = switch (category) {
                case "distances" -> isDistanceStat(id);
                case "time"      -> isTimeStat(id);
                case "counts"    -> isCountStat(id);
                default          -> false;
            };
            if (include) {
                String path  = rl.getPath();
                String label = isDistanceStat(id) ? toLabel(path.substring(0, path.length() - 7)) : toLabel(path);
                result.add(new String[]{id, label});
            }
        });
        result.sort(Comparator.comparing(a -> a[1]));
        return result.toArray(new String[0][]);
    }

    private final Font                font;
    private final Consumer<StatEntry> onPick;    // a stat was clicked in add mode
    private final Runnable            rebuild;   // the host's rebuildWidgets(): the pane's buttons depend on its state

    // Combo mode: the row being added to, or null in add mode
    private StatEntry combo;

    private int    categoryIdx = 0;
    private String search      = "";             // kept here so it survives the host rebuilding widgets

    private List<ItemStack> displayedItems       = new ArrayList<>();
    private List<String[]>  displayedCustomStats = new ArrayList<>();

    private int paneX, paneY, paneW, paneH;
    private int gridX, gridY, gridW, gridH;
    private int cols = MIN_COLS;    // grid columns, set by init() from the pane's width
    private final Scrollbar bar = new Scrollbar();   // shared by the grid and the text lists
    private int visibleRows;
    private int scrollOffset = 0;
    private int catBarY;

    private Set<Item> craftableItemsCache = null;

    // Namespaces expanded in the advancements tree (empty = everything collapsed by default).
    private final Set<String> expandedAdv = new HashSet<>();

    StatPickerPane(Font font, Consumer<StatEntry> onPick, Runnable rebuild) {
        this.font    = font;
        this.onPick  = onPick;
        this.rebuild = rebuild;
    }

    // ── Combo mode ─────────────────────────────────────────────────────────

    /** Switch to combo mode for {@code entry}: lock to its category; clicks add or remove members. */
    void startCombo(StatEntry entry) {
        combo        = entry;
        categoryIdx  = categoryFor(entry);
        scrollOffset = 0;
        search       = "";
        rebuild.run();
    }

    /** Back to add mode, on the same category. */
    void endCombo() {
        if (combo == null) return;
        combo        = null;
        scrollOffset = 0;
        search       = "";
        rebuild.run();
    }

    /** The row being combined, or null in add mode. */
    StatEntry combo() {
        return combo;
    }

    /** The picker category an entry's targets come from. */
    private static int categoryFor(StatEntry e) {
        String key = !"custom".equals(e.statType) ? e.statType
                   : isDistanceStat(e.targetId) ? "general_distances"
                   : isTimeStat(e.targetId)     ? "general_time"
                   : "general_counts";
        for (int i = 0; i < STAT_TYPES.length; i++)
            if (STAT_TYPES[i].equals(key)) return i;
        return 0;
    }

    /**
     * How a General stat prints a sample number. General: Counts mixes plain counts with
     * damage (shown in tenths), so a combo only takes stats that print the same way.
     */
    private static String formatProbe(String customId) {
        Identifier loc = Identifier.tryParse(customId);
        if (loc == null) return "";
        return BuiltInRegistries.CUSTOM_STAT.getOptional(loc)
            .map(x -> Stats.CUSTOM.get(x).format(123456)).orElse("");
    }

    /** Add the target to the combo, or take it out if it's already in. The last one always stays. */
    private void toggleComboMember(String target) {
        List<String> all = combo.allTargets();
        if (all.contains(target)) {
            if (all.size() == 1) return;
            all.remove(target);
        } else {
            all.add(target);
        }
        if (!all.get(0).equals(combo.targetId)) {
            // The first member was taken out: the next one becomes the entry's named target.
            combo.targetId = all.get(0);
            combo.label    = labelFor(STAT_TYPES[categoryIdx], combo.targetId);
        }
        combo.comboTargets = all.size() > 1 ? new ArrayList<>(all.subList(1, all.size())) : null;
    }

    private boolean isComboMember(String target) {
        return combo != null && combo.allTargets().contains(target);
    }

    // ── Categories ─────────────────────────────────────────────────────────

    /**
     * Totals offered at the top of a grid category, as {@code StatEntry.TOTAL_*} keys. The
     * single-stat totals share their category's key, so the category name is the total's key.
     */
    private static List<String> totalsFor(String type) {
        return switch (type) {
            case "block_mined", "item_used", "item_crafted", "item_broken",
                 "item_picked_up", "item_dropped" -> List.of(type);
            case "entity_killed_by" -> List.of(StatEntry.TOTAL_KILLED_BY, StatEntry.TOTAL_KILLED_BY_PLAYERS,
                                               StatEntry.TOTAL_OTHER_DEATHS);
            default -> List.of();
        };
    }

    private boolean isTextList() {
        String t = STAT_TYPES[categoryIdx];
        return t.equals("general_counts") || t.equals("general_distances") || t.equals("general_time")
            || t.equals("advancement_individual");
    }

    private String[][] currentTextData() {
        return switch (STAT_TYPES[categoryIdx]) {
            case "general_counts" -> {
                if (cachedCounts == null) cachedCounts = buildCustomStats("counts");
                yield cachedCounts;
            }
            case "general_distances" -> {
                if (cachedDistances == null) cachedDistances = buildCustomStats("distances");
                yield cachedDistances;
            }
            case "general_time" -> {
                if (cachedTime == null) cachedTime = buildCustomStats("time");
                yield cachedTime;
            }
            default -> new String[0][];
        };
    }

    /**
     * The Advancements tab as a collapsible tree. Rows are tagged in slot 0:
     * <ul>
     *   <li>{@code "#all"}   — grand total across all namespaces (slot 2 = display text)</li>
     *   <li>{@code "#ns"}    — namespace header (slot 1 = namespace, slot 2 = display text)</li>
     *   <li>{@code "#nsall"} — total for one namespace (slot 1 = namespace)</li>
     *   <li>{@code "#adv"}   — an advancement (slot 1 = id, slot 2 = title)</li>
     * </ul>
     * A search auto-expands every group and hides the total rows (you're hunting a specific one).
     */
    private List<String[]> buildGroupedAdvRows(String search) {
        List<String[]> rows = new ArrayList<>();
        boolean searching = !search.isEmpty();
        Map<String, List<String[]>> grouped = Advancements.groupedByNamespace(Minecraft.getInstance());

        // Grand total first — a running count across every namespace.
        if (!searching && !grouped.isEmpty())
            rows.add(new String[]{"#all", "", "All Advancements"});

        for (Map.Entry<String, List<String[]>> e : grouped.entrySet()) {
            String ns = e.getKey();
            List<String[]> items = e.getValue();
            if (searching) {
                List<String[]> filtered = new ArrayList<>();
                for (String[] it : items)
                    if (it[1].toLowerCase().contains(search) || it[0].contains(search)) filtered.add(it);
                items = filtered;
            }
            if (items.isEmpty()) continue;
            boolean collapsed = !searching && !expandedAdv.contains(ns);
            rows.add(new String[]{"#ns", ns, (collapsed ? "+ " : "- ") + toLabel(ns) + " (" + items.size() + ")"});
            if (!collapsed) {
                // First entry under a namespace is its own total.
                if (!searching) rows.add(new String[]{"#nsall", ns, "All"});
                for (String[] it : items) rows.add(new String[]{"#adv", it[0], it[1]});
            }
        }
        return rows;
    }

    // ── Layout ─────────────────────────────────────────────────────────────

    boolean contains(double mx, double my) {
        return mx >= paneX && mx < paneX + paneW && my >= paneY && my < paneY + paneH;
    }

    /** Lay the pane out in its rectangle and add its buttons and search box. Call from the host's init(). */
    void init(int x, int y, int w, int h, Consumer<AbstractWidget> add) {
        paneX = x;
        paneY = y;
        paneW = w;
        paneH = h;

        cols  = Math.max(MIN_COLS, (w - 16) / CELL_SIZE);   // as many columns as the pane's width holds
        gridW = cols * CELL_SIZE;
        gridX = x + (w - gridW - 6) / 2;          // centred, leaving room for the scrollbar on the right

        catBarY     = y + 4;
        int searchY = catBarY + CAT_BAR_H + 4;
        gridY       = searchY + 18 + 4;
        int bottom  = y + h - 4;

        if (combo == null) {
            add.accept(Button.builder(Component.literal("<"), btn -> {
                categoryIdx = (categoryIdx + STAT_TYPES.length - 1) % STAT_TYPES.length;
                scrollOffset = 0;
                search = "";
                rebuild.run();
            }).bounds(gridX, catBarY, 20, CAT_BAR_H).build());

            add.accept(Button.builder(Component.literal(">"), btn -> {
                categoryIdx = (categoryIdx + 1) % STAT_TYPES.length;
                scrollOffset = 0;
                search = "";
                rebuild.run();
            }).bounds(gridX + gridW - 20, catBarY, 20, CAT_BAR_H).build());

            // A grid category's totals sit at its top, one button each; the grid moves down under them.
            if (!isTextList()) {
                for (String what : totalsFor(STAT_TYPES[categoryIdx])) {
                    add.accept(Button.builder(Component.literal("Add " + StatEntry.total(what).label),
                            btn -> onPick.accept(StatEntry.total(what))
                    ).bounds(gridX, gridY, gridW, 20).build());
                    gridY += 24;
                }
            }

            if (categoryIdx == 0) {
                int bx = gridX + (gridW - 140) / 2;
                add.accept(Button.builder(Component.literal("Add Phantom Timer"),
                        btn -> onPick.accept(StatEntry.phantom())
                ).bounds(bx, gridY + 10, 140, 20).build());
                // K/D ratios: worked out from kills and deaths, so there's no item to pick.
                int kdY = gridY + 34;
                for (String what : List.of(StatEntry.TOTAL_KD_PVE, StatEntry.TOTAL_KD_PVP, StatEntry.TOTAL_KD_ALL)) {
                    add.accept(Button.builder(Component.literal("Add " + StatEntry.total(what).label),
                            btn -> onPick.accept(StatEntry.total(what))
                    ).bounds(bx, kdY, 140, 20).build());
                    kdY += 24;
                }
            }
        } else {
            add.accept(Button.builder(Component.literal("Done"), btn -> endCombo())
                    .bounds(gridX, bottom - 20, gridW, 20).build());
            bottom -= 24;
        }

        gridH       = Math.max(CELL_SIZE, bottom - gridY);
        visibleRows = Math.max(1, gridH / CELL_SIZE);
        scrollOffset = Math.min(scrollOffset, maxScroll());   // a resize can change the column count, and so the row count

        EditBox searchBox = new EditBox(font, gridX, searchY, gridW, 18, Component.literal("Search"));
        searchBox.setMaxLength(64);
        searchBox.setHint(Component.literal("Search..."));
        searchBox.setValue(search);
        searchBox.setResponder(text -> {
            search = text;
            scrollOffset = 0;
            updateDisplayedItems();
        });
        add.accept(searchBox);

        updateDisplayedItems();
        scrollOffset = Math.max(0, Math.min(maxScroll(), scrollOffset));
    }

    private void updateDisplayedItems() {
        String search = this.search.trim().toLowerCase();

        if (isTextList()) {
            displayedItems = List.of();
            // Individual advancements render as a collapsible per-namespace tree.
            if (STAT_TYPES[categoryIdx].equals("advancement_individual")) {
                displayedCustomStats = buildGroupedAdvRows(search);
                return;
            }
            displayedCustomStats = new ArrayList<>();
            // Distances get a total row first, like All Advancements; hidden while searching.
            if (combo == null && search.isEmpty() && STAT_TYPES[categoryIdx].equals("general_distances"))
                displayedCustomStats.add(new String[]{"#total", StatEntry.TOTAL_DISTANCE,
                        StatEntry.total(StatEntry.TOTAL_DISTANCE).label});
            String comboFormat = combo != null ? formatProbe(combo.targetId) : null;
            for (String[] stat : currentTextData()) {
                if (comboFormat != null && !comboFormat.equals(formatProbe(stat[0]))) continue;
                if (search.isEmpty() || stat[1].toLowerCase().contains(search) || stat[0].contains(search))
                    displayedCustomStats.add(stat);
            }
            return;
        }

        if (categoryIdx == 0) {
            displayedItems = List.of();
            displayedCustomStats = List.of();
            return;
        }

        String type    = STAT_TYPES[categoryIdx];
        boolean isEntity  = type.startsWith("entity_");
        boolean isBlock   = type.equals("block_mined");
        boolean isBroken  = type.equals("item_broken");
        boolean isCrafted = type.equals("item_crafted");

        if (isCrafted && craftableItemsCache == null) {
            var mc  = net.minecraft.client.Minecraft.getInstance();
            var srv = mc.getSingleplayerServer();
            if (srv != null) {
                craftableItemsCache = new HashSet<>();
                for (RecipeHolder<?> h : srv.getRecipeManager().getRecipes()) {
                    if (!(h.value() instanceof CraftingRecipe cr)) continue;
                    for (var disp : cr.display()) {
                        SlotDisplay sd = disp.result();
                        if (sd instanceof SlotDisplay.ItemStackSlotDisplay isd) {
                            Item it = isd.stack().item().value();
                            if (it != Items.AIR) craftableItemsCache.add(it);
                        }
                    }
                }
            }
        }

        displayedItems = BuiltInRegistries.ITEM.stream()
            .filter(i -> i != Items.AIR)
            .filter(i -> {
                Identifier id = BuiltInRegistries.ITEM.getKey(i);
                if (id == null) return false;
                if (isEntity)  return id.getPath().endsWith("_spawn_egg");
                if (isBlock)   return i instanceof BlockItem bi
                    && bi.getBlock().defaultDestroyTime() >= 0
                    && bi.getBlock().defaultDestroyTime() < 3_600_000;
                if (isBroken)  return new ItemStack(i).isDamageableItem();
                if (isCrafted) {
                    if (craftableItemsCache != null) return craftableItemsCache.contains(i);
                    return !(i instanceof BlockItem) && !id.getPath().endsWith("_spawn_egg");
                }
                return !id.getPath().endsWith("_spawn_egg");
            })
            .filter(i -> {
                if (search.isEmpty()) return true;
                Identifier id = BuiltInRegistries.ITEM.getKey(i);
                return id != null && (id.getPath().contains(search)
                    || i.getDescriptionId().toLowerCase().contains(search));
            })
            .map(ItemStack::new)
            .toList();
    }

    // ── Drawing ────────────────────────────────────────────────────────────

    private int textRows() {
        return Math.max(1, gridH / TEXT_ROW_H);
    }

    private int maxScroll() {
        if (isTextList()) return Math.max(0, displayedCustomStats.size() - textRows());
        return Math.max(0, (displayedItems.size() + cols - 1) / cols - visibleRows);
    }

    /**
     * Draw the pane (its widgets are drawn by the host). Returns the grid item under the
     * mouse, for the host to show as a tooltip in screen coordinates, or null.
     */
    ItemStack render(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        // Pane box, matching the config panel's
        g.fill(paneX - 1, paneY - 1, paneX + paneW + 1, paneY + paneH + 1, 0xFF555555);
        g.fill(paneX,     paneY,     paneX + paneW,     paneY + paneH,     0xFF1E1E1E);

        // Category bar. In combo mode it names the row being added to instead.
        g.fill(gridX, catBarY, gridX + gridW, catBarY + CAT_BAR_H, 0xFF2A2A2A);
        g.fill(gridX, catBarY, gridX + gridW, catBarY + 1, 0xFF636363);
        g.fill(gridX, catBarY + CAT_BAR_H - 1, gridX + gridW, catBarY + CAT_BAR_H, 0xFF636363);
        String barText = combo != null ? "Combo: " + combo.fullLabel() : CAT_LABELS[categoryIdx];
        int barRoom = combo != null ? gridW - 8 : gridW - 48;    // the arrows take 20px each side
        g.centeredText(font, Component.literal(fit(barText, barRoom)), gridX + gridW / 2, catBarY + 6,
                combo != null ? 0xFF55FF55 : 0xFFFFAA00);

        if (categoryIdx == 0) {
            bar.set(0, 0, 0, 0, 0);   // no list on the phantom page, so no bar to catch clicks
            return null;
        }

        if (isTextList()) {
            renderTextList(g, mouseX, mouseY);
            return null;
        }

        int gh = visibleRows * CELL_SIZE;
        g.fill(gridX - 1, gridY - 1, gridX + gridW + 1, gridY + gh + 1, 0xFF555555);
        g.fill(gridX, gridY, gridX + gridW, gridY + gh, 0xFF181818);

        int startIdx = scrollOffset * cols;
        int count    = Math.min(visibleRows * cols, displayedItems.size() - startIdx);
        ItemStack hoveredStack = null;
        for (int i = 0; i < count; i++) {
            int col = i % cols, row = i / cols;
            int ix = gridX + col * CELL_SIZE + 1;
            int iy = gridY + row * CELL_SIZE + 1;
            boolean hovered = mouseX >= ix && mouseX < ix + CELL_SIZE - 2
                           && mouseY >= iy && mouseY < iy + CELL_SIZE - 2;
            if (hovered) {
                g.fill(ix - 1, iy - 1, ix + CELL_SIZE - 1, iy + CELL_SIZE - 1, 0x60FFFFFF);
                hoveredStack = displayedItems.get(startIdx + i);
            }
            if (combo != null && isComboMember(buildEntry(displayedItems.get(startIdx + i).getItem()).targetId))
                g.fill(ix - 1, iy - 1, ix + CELL_SIZE - 1, iy + CELL_SIZE - 1, 0x8055FF55);
            g.item(displayedItems.get(startIdx + i), ix, iy);
        }

        bar.set(gridX + gridW + 2, gridY, gh, visibleRows, (displayedItems.size() + cols - 1) / cols);
        bar.draw(g, scrollOffset);
        return hoveredStack;
    }

    private void renderTextList(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int tvr = textRows();
        int gh  = tvr * TEXT_ROW_H;

        g.fill(gridX - 1, gridY - 1, gridX + gridW + 1, gridY + gh + 1, 0xFF555555);
        g.fill(gridX, gridY, gridX + gridW, gridY + gh, 0xFF181818);

        int count = Math.min(tvr, displayedCustomStats.size() - scrollOffset);
        for (int i = 0; i < count; i++) {
            String[] stat = displayedCustomStats.get(scrollOffset + i);
            int ry = gridY + i * TEXT_ROW_H;
            boolean hovered = mouseX >= gridX && mouseX < gridX + gridW
                           && mouseY >= ry && mouseY < ry + TEXT_ROW_H;
            if (hovered) g.fill(gridX, ry, gridX + gridW, ry + TEXT_ROW_H, 0x60FFFFFF);
            if (stat.length < 3 && isComboMember(stat[0]))
                g.fill(gridX, ry, gridX + gridW, ry + TEXT_ROW_H, 0x8055FF55);
            String kind = stat.length >= 3 ? stat[0] : "";
            switch (kind) {
                case "#all", "#total" -> // Grand total — aqua, flush left.
                    g.text(font, Component.literal(fit(stat[2], gridW - 6)), gridX + 3, ry + 2, 0xFF55FFFF);
                case "#ns"    -> // Namespace header — gold, flush left.
                    g.text(font, Component.literal(fit(stat[2], gridW - 6)), gridX + 3, ry + 2, 0xFFFFAA00);
                case "#nsall" -> // Namespace total — aqua, indented.
                    g.text(font, Component.literal(fit(stat[2], gridW - 6 - ADV_INDENT)), gridX + 3 + ADV_INDENT, ry + 2, 0xFF55FFFF);
                case "#adv"   -> // Advancement — white, indented.
                    g.text(font, Component.literal(fit(stat[2], gridW - 6 - ADV_INDENT)), gridX + 3 + ADV_INDENT, ry + 2, 0xFFFFFFFF);
                default       -> // Flat text-list rows (General stats).
                    g.text(font, Component.literal(fit(stat[1], gridW - 6)), gridX + 3, ry + 2, 0xFFFFFFFF);
            }
        }

        bar.set(gridX + gridW + 2, gridY, gh, tvr, displayedCustomStats.size());
        bar.draw(g, scrollOffset);
    }

    /** {@code s} shortened with ".." to fit {@code maxPx}, the pane being narrower than some names. */
    private String fit(String s, int maxPx) {
        if (font.width(s) <= maxPx) return s;
        while (!s.isEmpty() && font.width(s + "..") > maxPx) s = s.substring(0, s.length() - 1);
        return s + "..";
    }

    // ── Input ──────────────────────────────────────────────────────────────

    /** A left click inside the list or grid. Returns true if it hit something. */
    boolean mouseClicked(double mx, double my) {
        int barOffset = bar.press(mx, my, scrollOffset);
        if (barOffset >= 0) {
            scrollOffset = barOffset;
            return true;
        }
        if (isTextList()) {
            int count = Math.min(textRows(), displayedCustomStats.size() - scrollOffset);
            for (int i = 0; i < count; i++) {
                int ry = gridY + i * TEXT_ROW_H;
                if (mx >= gridX && mx < gridX + gridW && my >= ry && my < ry + TEXT_ROW_H) {
                    String[] stat = displayedCustomStats.get(scrollOffset + i);
                    if (combo != null) {
                        if (stat.length < 3) toggleComboMember(stat[0]);
                        return true;
                    }
                    String kind = stat.length >= 3 ? stat[0] : "";
                    // Namespace header: toggle collapse.
                    if ("#ns".equals(kind)) {
                        if (!expandedAdv.remove(stat[1])) expandedAdv.add(stat[1]);
                        updateDisplayedItems();
                        scrollOffset = Math.min(scrollOffset, maxScroll());
                        return true;
                    }
                    onPick.accept(switch (kind) {
                        case "#all"   -> new StatEntry("advancement_total", null, "Advancements");
                        case "#total" -> StatEntry.total(stat[1]);
                        case "#nsall" -> new StatEntry("advancement_total", stat[1], toLabel(stat[1]));
                        case "#adv"   -> new StatEntry("advancement", stat[1], stat[2]);
                        default       -> new StatEntry("custom", stat[0], stat[1]);
                    });
                    return true;
                }
            }
            return false;
        }

        if (categoryIdx == 0) return false;
        int startIdx = scrollOffset * cols;
        int count    = Math.min(visibleRows * cols, displayedItems.size() - startIdx);
        for (int i = 0; i < count; i++) {
            int col = i % cols, row = i / cols;
            int ix = gridX + col * CELL_SIZE + 1;
            int iy = gridY + row * CELL_SIZE + 1;
            if (mx >= ix && mx < ix + CELL_SIZE - 2 && my >= iy && my < iy + CELL_SIZE - 2) {
                StatEntry picked = buildEntry(displayedItems.get(startIdx + i).getItem());
                if (combo != null) toggleComboMember(picked.targetId);
                else               onPick.accept(picked);
                return true;
            }
        }
        return false;
    }

    void mouseScrolled(double scrollY) {
        scrollOffset = Math.max(0, Math.min(maxScroll(), scrollOffset - (int) Math.signum(scrollY)));
    }

    /** A left drag. Moves the list while its scrollbar is held; returns true if it was. */
    boolean mouseDragged(double my) {
        if (!bar.dragging()) return false;
        scrollOffset = bar.drag(my);
        return true;
    }

    void mouseReleased() { bar.release(); }

    // ── Entries and labels ─────────────────────────────────────────────────

    private StatEntry buildEntry(Item item) {
        String type = STAT_TYPES[categoryIdx];
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        if (id == null) return StatEntry.phantom();

        boolean isEntity = type.startsWith("entity_");
        boolean isBlock  = type.equals("block_mined");
        String targetId, baseName;
        if (isEntity) {
            String path       = id.getPath();
            String entityPath = path.endsWith("_spawn_egg") ? path.substring(0, path.length() - 10) : path;
            targetId = id.getNamespace() + ":" + entityPath;
            baseName = toLabel(entityPath);
        } else if (isBlock && item instanceof BlockItem bi) {
            Identifier blockId = BuiltInRegistries.BLOCK.getKey(bi.getBlock());
            targetId = blockId != null ? blockId.toString() : id.toString();
            baseName = toLabel(id.getPath());
        } else {
            targetId = id.toString();
            baseName = toLabel(id.getPath());
        }
        return new StatEntry(type, targetId, withAction(type, baseName));
    }

    private static String withAction(String type, String baseName) {
        return switch (type) {
            case "block_mined"      -> baseName + " Mined";
            case "item_used"        -> baseName + " Used";
            case "item_crafted"     -> baseName + " Crafted";
            case "item_broken"      -> baseName + " Broken";
            case "item_picked_up"   -> baseName + " Picked Up";
            case "item_dropped"     -> baseName + " Dropped";
            case "entity_killed"    -> baseName + " Killed";
            case "entity_killed_by" -> "Killed by " + baseName;
            default -> baseName;
        };
    }

    /** The label a fresh entry for this target would get, as if it had been picked on its own. */
    private String labelFor(String type, String targetId) {
        if (type.startsWith("general_")) {
            for (String[] row : currentTextData())
                if (row[0].equals(targetId)) return row[1];
            return targetId;
        }
        Identifier id = Identifier.tryParse(targetId);
        return withAction(type, toLabel(id != null ? id.getPath() : targetId));
    }

    private static String toLabel(String path) {
        String[] parts = path.replace('/', ' ').replace('_', ' ').split(" ");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (!part.isEmpty()) {
                if (!sb.isEmpty()) sb.append(' ');
                sb.append(Character.toUpperCase(part.charAt(0)));
                if (part.length() > 1) sb.append(part.substring(1));
            }
        }
        return sb.toString();
    }
}
