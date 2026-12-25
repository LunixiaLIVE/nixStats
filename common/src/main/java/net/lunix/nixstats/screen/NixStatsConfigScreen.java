package net.lunix.nixstats.screen;

import net.lunix.nixstats.NixStatsConfig;
import net.lunix.nixstats.StatEntry;
import net.lunix.nixstats.StatNameMode;
import net.lunix.nixstats.StatSidebar;
import net.minecraft.client.Minecraft;
import net.lunix.nixstats.mixin.GuiGraphicsExtractorAccessor;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class NixStatsConfigScreen extends Screen {

    private static final int[] PRESET_COLORS = {
        0xFF55FF55, 0xFF00AA00, 0xFF55FFFF, 0xFF00AAAA,
        0xFF5555FF, 0xFF0000AA, 0xFFFF55FF, 0xFFAA00AA,
        0xFFFF5555, 0xFFFFAA00, 0xFFFFFF55, 0xFFFFFFFF
    };

    // Left to right: picker pane | config panel | preview. These widths, plus the natural
    // height below, are the smallest canvas the layout needs; the whole window scales down
    // to fit when the GUI canvas is smaller than that (small windows, high GUI scale).
    private static final int MARGIN        = 8;
    private static final int GAP           = 10;
    private static final int PANEL_MIN_W   = 240;
    private static final int PANEL_MAX_W   = 300;
    private static final int PREVIEW_MIN_W = 100;   // the preview shrinks to whatever room it gets past this
    private static final int DESIGN_MIN_W  =
        MARGIN + StatPickerPane.WIDTH + GAP + PANEL_MIN_W + GAP + PREVIEW_MIN_W + MARGIN;
    private static final int DESIGN_MIN_H  = 320;

    private static boolean tempLoaded        = false;
    private static String  tempTitle;
    private static float   tempScale;
    private static float   tempTextScale;
    private static int     tempIconGap;
    private static int     tempLabelPad;
    private static int     tempValuePad;
    private static int     tempEmptyLabelWidth;
    private static boolean tempAbbreviateValues;
    private static int     tempSyncInterval;
    private static int     tempColorRested;
    private static int     tempColorWarning;
    private static int     tempColorCritical;
    private static float   tempThresholdWarning;
    private static float   tempThresholdCritical;
    private static float   tempHudOpacity;
    private static StatNameMode tempStatNameMode = StatNameMode.NAMES;
    private static List<StatEntry> tempStats;
    private static int     swatchSelRested;
    private static int     swatchSelWarning;
    private static int     swatchSelCritical;

    private static final String[] COLOR_ROW_LABELS = { "Rested:", "Warning:", "Critical:" };

    private final Screen parent;

    // Layout — set each init
    private int panelX, panelW;
    private int boxTop, boxBottom;
    private int titleEditY, topSpinnersY;
    private int colorHeaderY, colorRowsBaseY, botSpinnersY;
    private int statsHeaderY, statsListBaseY, buttonsY;
    private int innerX, innerW;

    // Scale-to-fit: everything is laid out in a virtual canvas (layoutW x layoutH)
    // then rendered through a uniform scale + offset so it always fits the screen.
    private float uiScale = 1f;
    private float uiOffX = 0f, uiOffY = 0f;
    private int layoutW, layoutH;

    // Scroll state — instance fields so they survive rebuildWidgets()
    private int statsScrollOffset = 0;
    private int statsScrollTop, statsScrollBottom;
    private int visibleStatRows;

    // Inline rename (pencil button): the stat row being renamed, -1 for none, and its edit box.
    private int     renamingIndex = -1;
    private EditBox renameBox;

    // The stat picker on the left. Made in the first init(), when the font is available, and
    // kept for the screen's life so its category, search and combo survive rebuildWidgets().
    private StatPickerPane picker;

    public NixStatsConfigScreen(Screen parent) {
        super(Component.literal("nixStats Config"));
        this.parent = parent;
    }

    // Real screen coords -> virtual (layout) coords
    private double vx(double rx) { return (rx - uiOffX) / uiScale; }
    private double vy(double ry) { return (ry - uiOffY) / uiScale; }

    @Override
    protected void init() {
        if (!tempLoaded) {
            NixStatsConfig cfg = NixStatsConfig.get();
            tempTitle             = cfg.sidebarTitle != null ? cfg.sidebarTitle : "nixStats";
            tempScale             = cfg.scale;
            tempTextScale         = cfg.textScale > 0 ? cfg.textScale : 1.0f;
            tempIconGap           = Math.max(0, Math.min(20, cfg.iconGap));
            tempLabelPad          = Math.max(0, Math.min(20, cfg.labelPad));
            tempValuePad          = Math.max(0, Math.min(20, cfg.valuePad));
            tempEmptyLabelWidth   = Math.max(0, Math.min(20, cfg.emptyLabelWidth));
            tempAbbreviateValues  = cfg.abbreviateValues;
            tempSyncInterval      = Math.max(1, Math.min(60, cfg.syncInterval));
            tempColorRested       = cfg.colorRested;
            tempColorWarning      = cfg.colorWarning;
            tempColorCritical     = cfg.colorCritical;
            tempThresholdWarning  = cfg.thresholdWarning;
            tempThresholdCritical = cfg.thresholdCritical;
            tempHudOpacity        = clampF(cfg.hudOpacity, 0f, 1f);
            tempStatNameMode      = cfg.statNameMode != null ? cfg.statNameMode : StatNameMode.NAMES;
            tempStats             = deepCopy(cfg.stats);
            swatchSelRested       = findSwatch(tempColorRested);
            swatchSelWarning      = findSwatch(tempColorWarning);
            swatchSelCritical     = findSwatch(tempColorCritical);
            tempLoaded = true;
        }

        // Compute scale-to-fit: lay out on a virtual canvas at least DESIGN_MIN_W x DESIGN_MIN_H,
        // then shrink it (never enlarge) to the window, so all three parts always fit.
        uiScale = Math.min(1f, Math.min((float) this.height / DESIGN_MIN_H, (float) this.width / DESIGN_MIN_W));
        layoutW = Math.round(this.width / uiScale);
        layoutH = Math.round(this.height / uiScale);
        uiOffX = 0f;
        uiOffY = 0f;

        // The config panel sits right of the picker, as wide as the room left for it allows
        int pickerX = MARGIN;
        panelX = pickerX + StatPickerPane.WIDTH + GAP;
        panelW = Math.max(PANEL_MIN_W, Math.min(PANEL_MAX_W, layoutW - panelX - GAP - PREVIEW_MIN_W - MARGIN));
        innerX = panelX + 6;
        innerW = panelW - 12;

        // Panel anchored near top; bottom buttons anchored to canvas bottom
        int panelY = 8;
        boxTop  = panelY;
        buttonsY = layoutH - 24;

        int y = panelY + 5;

        titleEditY       = y; y += 22;
        topSpinnersY     = y; y += 26;
        colorHeaderY     = y; y += 14;
        colorRowsBaseY   = y; y += 18;
        botSpinnersY     = y; y += 26;
        y += 10;                      // blank line above the Names toggle
        statsHeaderY     = y; y += 14;
        y += 10;                      // blank line below it, before the stats list
        statsListBaseY   = y;

        // Stats scroll area fills remaining space above the bottom buttons.
        // Layout from bottom: buttonsY -> 4px gap -> boxBottom -> 3px gap -> scrollBottom
        statsScrollTop    = statsListBaseY;
        int desiredBottom = buttonsY - 4;
        int rawScrollH    = desiredBottom - 3 - statsScrollTop;
        visibleStatRows   = Math.max(1, rawScrollH / 16);
        statsScrollBottom = statsScrollTop + visibleStatRows * 16;
        boxBottom         = statsScrollBottom + 3;
        // Push buttons down if panel ended up taller than expected (tiny screens)
        buttonsY          = Math.max(boxBottom + 4, layoutH - 24);

        // Clamp scroll offset after a stat removal or screen resize
        int n = tempStats != null ? tempStats.size() : 0;
        statsScrollOffset = Math.max(0, Math.min(Math.max(0, n - visibleStatRows), statsScrollOffset));

        // ── Widgets (fixed-position sections only; stat rows handled manually) ──

        EditBox titleBox = new EditBox(font, innerX, titleEditY, innerW, 16,
                Component.literal("Sidebar Title"));
        titleBox.setMaxLength(32);
        titleBox.setHint(Component.literal("Sidebar Title..."));
        titleBox.setValue(tempTitle);
        titleBox.setResponder(t -> tempTitle = t);
        addRenderableWidget(titleBox);

        // Scale/Text/Pad/Sync (top) and Warning/Critical (threshold) render as custom
        // up/down spinners — see drawSpinnerRow() / spinnerRowClick().

        // Name mode - left-aligned, with a blank line above for breathing room. Cycles
        // Names -> Abbrev -> None, and the caption is always the mode now in effect.
        // Affects the HUD (and the live preview) only; the list below always shows full
        // labels so rows stay tellable apart while configuring.
        addRenderableWidget(Button.builder(namesButtonLabel(), b -> {
            tempStatNameMode = tempStatNameMode.next();
            b.setMessage(namesButtonLabel());
        }).bounds(innerX, statsHeaderY - 1, 84, 14).build());

        // Value format - right-aligned on the same row, so it clears the centred
        // "- Stats -" header sitting between the two buttons.
        addRenderableWidget(Button.builder(valuesButtonLabel(), b -> {
            tempAbbreviateValues = !tempAbbreviateValues;
            b.setMessage(valuesButtonLabel());
        }).bounds(innerX + innerW - 84, statsHeaderY - 1, 84, 14).build());

        // Stat picker, full height on the left
        if (picker == null) picker = new StatPickerPane(font, this::addPicked, this::rebuildWidgets);
        picker.init(pickerX, boxTop, StatPickerPane.WIDTH, layoutH - MARGIN - boxTop, this::addRenderableWidget);

        // Rename box over the row being renamed, while it's scrolled into view
        renameBox = null;
        int renameRel = renamingIndex - statsScrollOffset;
        if (tempStats != null && renamingIndex >= 0 && renamingIndex < tempStats.size()
                && renameRel >= 0 && renameRel < visibleStatRows) {
            StatEntry entry = tempStats.get(renamingIndex);
            int rowY = statsScrollTop + renameRel * 16;
            int boxX = innerX + 44;
            renameBox = new EditBox(font, boxX, rowY + 1, innerX + innerW - 64 - boxX, 12,
                    Component.literal("Stat name"));
            renameBox.setMaxLength(48);
            renameBox.setValue(entry.fullLabel());
            renameBox.setHint(Component.literal(entry.autoLabel()));   // shown once cleared: what an empty name goes back to
            addRenderableWidget(renameBox);
            setFocused(renameBox);
        } else {
            renamingIndex = -1;
        }

        // Bottom buttons
        int bx = panelX;
        addRenderableWidget(Button.builder(Component.literal("Set Position"), btn -> {
            applyToConfig();
            NixStatsConfig.save();
            minecraft.setScreenAndShow(new PositionScreen(this));
        }).bounds(bx, buttonsY, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Save"), btn -> {
            applyToConfig();
            NixStatsConfig.save();
            tempLoaded = false;
            minecraft.setScreenAndShow(parent);
        }).bounds(bx + 110, buttonsY, 60, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), btn -> {
            tempLoaded = false;
            minecraft.setScreenAndShow(parent);
        }).bounds(bx + 180, buttonsY, 60, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(), mouseY = g.mouseY();
        // Dim backdrop in real screen space (covers the whole screen, unscaled)
        g.fill(0, 0, this.width, this.height, 0xC0101010);

        // Virtual mouse coords for hover/hit-testing inside the scaled panel
        int vMouseX = (int) vx(mouseX);
        int vMouseY = (int) vy(mouseY);

        g.pose().pushMatrix();
        g.pose().translate(uiOffX, uiOffY);
        g.pose().scale(uiScale, uiScale);

        g.centeredText(font, title, panelX + panelW / 2, 4, 0xFFFFFF);

        // Main box
        g.fill(panelX - 1, boxTop - 1, panelX + panelW + 1, boxBottom + 1, 0xFF555555);
        g.fill(panelX,     boxTop,     panelX + panelW,     boxBottom,     0xFF1E1E1E);

        // Top settings row — the six sizing spinners (Scale / Text / IGap / LPad / VPad / ECol)
        drawSpinnerRow(g, 0, 6, topSpinnersY, vMouseX, vMouseY);

        // Phantom colors section header
        g.centeredText(font, Component.literal("─ Phantom Colors ─"),
                panelX + panelW / 2, colorHeaderY + 2, 0x888888);

        // Compact color line: label + current-color swatch per role (click to cycle presets)
        int[] rowColors = { tempColorRested, tempColorWarning, tempColorCritical };
        for (int row = 0; row < 3; row++) {
            int cellX = innerX + row * (innerW / 3);
            g.text(font, Component.literal(COLOR_ROW_LABELS[row]), cellX, colorRowsBaseY + 3, 0xFFCCCCCC);
            int swX = cellX + font.width(COLOR_ROW_LABELS[row]) + 4;
            int swY = colorRowsBaseY + 1;
            g.fill(swX - 1, swY - 1, swX + 13, swY + 13, 0xFFAAAAAA);
            g.fill(swX, swY, swX + 12, swY + 12, rowColors[row]);
        }

        // Bottom row — Sync / Warning / Critical / Opacity up-down spinners
        drawSpinnerRow(g, 6, 4, botSpinnersY, vMouseX, vMouseY);

        // Stats section header
        g.centeredText(font, Component.literal("─ Stats ─"),
                panelX + panelW / 2, statsHeaderY + 2, 0x888888);

        // Scroll area background
        g.fill(innerX - 2, statsScrollTop, innerX + innerW + 2, statsScrollBottom, 0xFF181818);

        // Stat rows — only the visible slice, rendered as manual fake buttons
        NixStatsConfig tmp = buildTempConfig();
        if (tempStats != null && !tempStats.isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            int n = tempStats.size();

            for (int rel = 0; rel < visibleStatRows; rel++) {
                int i = statsScrollOffset + rel;
                if (i >= n) break;
                StatEntry entry = tempStats.get(i);
                int rowY = statsScrollTop + rel * 16;

                // The row the picker is adding to, while it's in combo mode
                if (entry == picker.combo())
                    g.fill(innerX - 2, rowY - 1, innerX + innerW + 2, rowY + 15, 0x5055FF55);

                // ↑ fake button
                boolean upHov = vMouseX >= innerX && vMouseX < innerX + 14
                             && vMouseY >= rowY  && vMouseY < rowY + 14;
                g.fill(innerX, rowY, innerX + 14, rowY + 14, upHov ? 0xFF666666 : 0xFF3A3A3A);
                drawUpArrow(g, innerX + 7, rowY + 7, i > 0 ? 0xFFFFFFFF : 0xFF555555);

                // ↓ fake button
                boolean downHov = vMouseX >= innerX + 16 && vMouseX < innerX + 30
                               && vMouseY >= rowY      && vMouseY < rowY + 14;
                g.fill(innerX + 16, rowY, innerX + 30, rowY + 14, downHov ? 0xFF666666 : 0xFF3A3A3A);
                drawDownArrow(g, innerX + 23, rowY + 7, i < n - 1 ? 0xFFFFFFFF : 0xFF555555);

                // × fake button
                boolean xHov = vMouseX >= innerX + innerW - 14 && vMouseX < innerX + innerW
                            && vMouseY >= rowY             && vMouseY < rowY + 14;
                g.fill(innerX + innerW - 14, rowY, innerX + innerW, rowY + 14,
                        xHov ? 0xFF883333 : 0xFF3A3A3A);
                drawX(g, innerX + innerW - 7, rowY + 7, 0xFFFF5555);

                // H/T/S fake button: follow the session Hotkey, always Total, always Session
                if (entry.supportsSession()) {
                    boolean modeHov = vMouseX >= innerX + innerW - 62 && vMouseX < innerX + innerW - 48
                                   && vMouseY >= rowY              && vMouseY < rowY + 14;
                    g.fill(innerX + innerW - 62, rowY, innerX + innerW - 48, rowY + 14,
                            modeHov ? 0xFF555577 : 0xFF3A3A3A);
                    String letter = StatEntry.MODE_TOTAL.equals(entry.mode) ? "T"
                                  : StatEntry.MODE_SESSION.equals(entry.mode) ? "S" : "H";
                    g.centeredText(font, Component.literal(letter), innerX + innerW - 55, rowY + 3,
                            "H".equals(letter) ? 0xFFAAAAAA : 0xFF55FFFF);
                }

                // ✎ fake button (rename)
                boolean penHov = vMouseX >= innerX + innerW - 46 && vMouseX < innerX + innerW - 32
                              && vMouseY >= rowY              && vMouseY < rowY + 14;
                g.fill(innerX + innerW - 46, rowY, innerX + innerW - 32, rowY + 14,
                        penHov ? 0xFF666633 : 0xFF3A3A3A);
                drawPencil(g, innerX + innerW - 39, rowY + 7);

                // + fake button (combine more of the same kind) — only where combining makes sense
                if (StatEntry.canCombine(entry)) {
                    boolean plusHov = vMouseX >= innerX + innerW - 30 && vMouseX < innerX + innerW - 16
                                   && vMouseY >= rowY              && vMouseY < rowY + 14;
                    g.fill(innerX + innerW - 30, rowY, innerX + innerW - 16, rowY + 14,
                            plusHov ? 0xFF336633 : 0xFF3A3A3A);
                    drawPlus(g, innerX + innerW - 23, rowY + 7, 0xFF55FF55);
                }

                // Icon (10×10 scaled from 16×16)
                ItemStack icon = StatSidebar.getIcon(entry);
                int iconX = innerX + 32;
                if (!icon.isEmpty()) {
                    g.pose().pushMatrix();
                    g.pose().translate(iconX, rowY + 3);
                    g.pose().scale(10f / 16f, 10f / 16f);
                    g.item(icon, 0, 0);
                    g.pose().popMatrix();
                }

                // The rename box covers label and value while this row is being renamed
                if (i == renamingIndex && renameBox != null) continue;

                // Value (right-aligned, before H/T/S, ✎, + and ×)
                int rawValue = StatSidebar.readStatValue(entry, mc);
                String valStr = StatSidebar.formatValue(entry, rawValue);
                int valColor  = StatSidebar.getValueColor(entry, rawValue, tmp);
                int valW = font.width(valStr);
                int valX = innerX + innerW - 64 - valW;
                g.text(font, valStr, valX, rowY + 4, valColor);

                // Label (truncated to fit between icon and value)
                int labelX    = iconX + 12;
                int maxLabelW = valX - labelX - 4;
                String label  = truncateLabel(entry.fullLabel(), maxLabelW);
                g.text(font, label, labelX, rowY + 4, 0xFFCCCCCC);
            }

            // Scrollbar (right of panel, only when needed)
            if (n > visibleStatRows) {
                int sbX    = panelX + panelW + 2;
                int sbH    = visibleStatRows * 16;
                int thumbH = Math.max(8, sbH * visibleStatRows / n);
                int maxOff = n - visibleStatRows;
                int thumbY = statsScrollTop + (maxOff > 0 ? (sbH - thumbH) * statsScrollOffset / maxOff : 0);
                g.fill(sbX, statsScrollTop, sbX + 4, statsScrollTop + sbH, 0xFF444444);
                g.fill(sbX, thumbY, sbX + 4, thumbY + thumbH, 0xFFAAAAAA);
            }
        }

        // Thin separator lines around scroll area
        g.fill(innerX - 2, statsScrollTop - 1,    innerX + innerW + 2, statsScrollTop,     0xFF444444);
        g.fill(innerX - 2, statsScrollBottom,      innerX + innerW + 2, statsScrollBottom + 1, 0xFF444444);

        // The picker pane, left
        ItemStack hoveredItem = picker.render(g, vMouseX, vMouseY);

        // Live preview — anchored to the right edge, vertically centred, shrunk to fit the
        // room right of the panel when the HUD at its own scale is bigger than that
        int previewW = StatSidebar.computeFrameWPx(tmp, minecraft.font, minecraft, tempScale);
        int previewH = Math.round(StatSidebar.frameH(tmp) * tempScale);
        int areaX = panelX + panelW + GAP;
        int areaW = layoutW - MARGIN - areaX;
        int areaH = layoutH - 2 * MARGIN - 12;            // 12: the "Preview:" caption
        if (areaW > 0 && previewW > 0 && previewH > 0) {
            float fit = Math.min(1f, Math.min((float) areaW / previewW, (float) areaH / previewH));
            int drawnW = Math.round(previewW * fit);
            int drawnH = Math.round(previewH * fit);
            int previewX = layoutW - MARGIN - drawnW;
            int previewY = Math.max(MARGIN + 12, (layoutH - drawnH) / 2);
            g.text(font, "Preview:", previewX, previewY - 12, 0xAAAAAA);
            g.pose().pushMatrix();
            g.pose().translate(previewX, previewY);
            g.pose().scale(fit, fit);
            StatSidebar.render(g, 0, 0, tempScale, tmp);
            g.pose().popMatrix();
        }

        // Vanilla widgets read the mouse from g; give them the virtual position inside the scaled panel
        GuiGraphicsExtractorAccessor mouse = (GuiGraphicsExtractorAccessor) g;
        mouse.nixstats$setMouseX(vMouseX);
        mouse.nixstats$setMouseY(vMouseY);
        try {
            super.extractRenderState(g);
        } finally {
            mouse.nixstats$setMouseX(mouseX);
            mouse.nixstats$setMouseY(mouseY);
        }

        g.pose().popMatrix();

        // Item name for the picker grid, placed with the real mouse position (outside the scaling)
        if (hoveredItem != null)
            g.setTooltipForNextFrame(font, hoveredItem.getHoverName(), mouseX, mouseY);
    }

    /** A stat picked in the left pane: add it to the list and scroll the list to show it. */
    private void addPicked(StatEntry entry) {
        if (tempStats == null) tempStats = new ArrayList<>();
        tempStats.add(entry);
        statsScrollOffset = Math.max(0, tempStats.size() - visibleStatRows);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        double mouseX = vx(event.x()), mouseY = vy(event.y());
        MouseButtonEvent translated = new MouseButtonEvent(mouseX, mouseY, event.buttonInfo());

        // A click anywhere outside the rename box keeps the new name
        int wasRenaming = renamingIndex;
        if (renameBox != null && !renameBox.isMouseOver(mouseX, mouseY)) commitRename();

        // A stat (or combo member) clicked in the picker's grid or list
        if (!consumed && event.isLeftMouse() && picker.contains(mouseX, mouseY)
                && picker.mouseClicked(mouseX, mouseY)) return true;

        // Compact color swatches: left-click = next preset, right-click = previous
        if (!consumed && (event.isLeftMouse() || event.isRightMouse())) {
            for (int row = 0; row < 3; row++) {
                int cellX = innerX + row * (innerW / 3);
                int swX = cellX + font.width(COLOR_ROW_LABELS[row]) + 4;
                int swY = colorRowsBaseY + 1;
                if (mouseX >= swX && mouseX < swX + 12 && mouseY >= swY && mouseY < swY + 12) {
                    cycleColor(row, event.isLeftMouse() ? 1 : -1);
                    return true;
                }
            }
        }

        // Up/down spinners (top settings row + threshold row)
        if (!consumed && event.isLeftMouse()) {
            if (spinnerRowClick(mouseX, mouseY, 0, 6, topSpinnersY)) return true;
            if (spinnerRowClick(mouseX, mouseY, 6, 4, botSpinnersY)) return true;
        }

        if (!consumed && event.isLeftMouse()) {
            // Stat row ↑↓ H/T/S ✎+× (manual hit-testing against visible rows)
            if (tempStats != null) {
                int n = tempStats.size();
                for (int rel = 0; rel < visibleStatRows; rel++) {
                    int i = statsScrollOffset + rel;
                    if (i >= n) break;
                    int rowY = statsScrollTop + rel * 16;
                    if (mouseY >= rowY && mouseY < rowY + 14) {
                        if (mouseX >= innerX && mouseX < innerX + 14) {
                            if (i > 0) {
                                StatEntry tmp = tempStats.remove(i);
                                tempStats.add(i - 1, tmp);
                                statsScrollOffset = Math.max(0, Math.min(
                                        Math.max(0, tempStats.size() - visibleStatRows), statsScrollOffset));
                                rebuildWidgets();
                            }
                            return true;
                        }
                        if (mouseX >= innerX + 16 && mouseX < innerX + 30) {
                            if (i < n - 1) {
                                StatEntry tmp = tempStats.remove(i);
                                tempStats.add(i + 1, tmp);
                                rebuildWidgets();
                            }
                            return true;
                        }
                        if (mouseX >= innerX + innerW - 62 && mouseX < innerX + innerW - 48
                                && tempStats.get(i).supportsSession()) {
                            // Cycle Hotkey -> Total -> Session -> Hotkey
                            StatEntry e = tempStats.get(i);
                            e.mode = e.mode == null ? StatEntry.MODE_TOTAL
                                   : StatEntry.MODE_TOTAL.equals(e.mode) ? StatEntry.MODE_SESSION
                                   : null;
                            return true;
                        }
                        if (mouseX >= innerX + innerW - 46 && mouseX < innerX + innerW - 32) {
                            // Clicking the pencil of the row already being renamed just closes the box
                            if (wasRenaming != i) {
                                renamingIndex = i;
                                rebuildWidgets();
                            }
                            return true;
                        }
                        if (mouseX >= innerX + innerW - 30 && mouseX < innerX + innerW - 16
                                && StatEntry.canCombine(tempStats.get(i))) {
                            // The picker edits this entry in place; Save/Cancel here still decides.
                            // The + of the row already being combined ends combo mode.
                            if (picker.combo() == tempStats.get(i)) picker.endCombo();
                            else                                    picker.startCombo(tempStats.get(i));
                            return true;
                        }
                        if (mouseX >= innerX + innerW - 14 && mouseX < innerX + innerW) {
                            StatEntry removed = tempStats.remove(i);
                            if (removed == picker.combo()) picker.endCombo();
                            statsScrollOffset = Math.max(0, Math.min(
                                    Math.max(0, tempStats.size() - visibleStatRows), statsScrollOffset));
                            rebuildWidgets();
                            return true;
                        }
                    }
                }
            }
        }
        return super.mouseClicked(translated, consumed);
    }

    /** Keep what's in the rename box. Empty, or the automatic label unchanged, means no custom name. */
    private void commitRename() {
        if (renameBox != null && tempStats != null && renamingIndex >= 0 && renamingIndex < tempStats.size()) {
            StatEntry entry = tempStats.get(renamingIndex);
            String name = renameBox.getValue().trim();
            entry.customName = name.isEmpty() || name.equals(entry.autoLabel()) ? null : name;
        }
        renamingIndex = -1;
        rebuildWidgets();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        // While renaming, Enter keeps the name and Escape drops the edit (rather than closing the screen)
        if (renameBox != null) {
            if (event.isConfirmation()) {
                commitRename();
                return true;
            }
            if (event.isEscape()) {
                renamingIndex = -1;
                rebuildWidgets();
                return true;
            }
        }
        // Escape in combo mode finishes the combo rather than closing the screen
        if (picker.combo() != null && event.isEscape()) {
            picker.endCombo();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        MouseButtonEvent translated = new MouseButtonEvent(vx(event.x()), vy(event.y()), event.buttonInfo());
        return super.mouseDragged(translated, dragX / uiScale, dragY / uiScale);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        MouseButtonEvent translated = new MouseButtonEvent(vx(event.x()), vy(event.y()), event.buttonInfo());
        return super.mouseReleased(translated);
    }

    @Override
    public void mouseMoved(double mx, double my) {
        super.mouseMoved(vx(mx), vy(my));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (renameBox != null) commitRename();   // the box is pinned to its row; don't scroll it away
        if (picker.contains(vx(mx), vy(my))) {
            picker.mouseScrolled(scrollY);
            return true;
        }
        int n = tempStats != null ? tempStats.size() : 0;
        int maxScroll = Math.max(0, n - visibleStatRows);
        if (maxScroll > 0) {
            statsScrollOffset = Math.max(0, Math.min(maxScroll,
                    statsScrollOffset - (int) Math.signum(scrollY)));
            return true;
        }
        return super.mouseScrolled(vx(mx), vy(my), scrollX, scrollY);
    }

    private void cycleColor(int row, int dir) {
        int sel = switch (row) {
            case 0 -> swatchSelRested;
            case 1 -> swatchSelWarning;
            default -> swatchSelCritical;
        };
        int next = sel < 0 ? (dir > 0 ? 0 : PRESET_COLORS.length - 1)
                           : (sel + dir + PRESET_COLORS.length) % PRESET_COLORS.length;
        int color = PRESET_COLORS[next];
        switch (row) {
            case 0 -> { tempColorRested   = color; swatchSelRested   = next; }
            case 1 -> { tempColorWarning  = color; swatchSelWarning  = next; }
            case 2 -> { tempColorCritical = color; swatchSelCritical = next; }
        }
    }

    private static final String[] SPIN_LABELS = { "Scale", "Text", "IGap", "LPad", "VPad", "ECol", "Sync", "Warn", "Crit", "Opac" };

    /** Draw a row of n up/down spinners starting at spinner id {@code startId}. */
    private void drawSpinnerRow(GuiGraphicsExtractor g, int startId, int n, int rowY, int vmx, int vmy) {
        int cellW = innerW / n;
        int ctrlY = rowY + 10;
        for (int c = 0; c < n; c++) {
            int id = startId + c;
            int cellX = innerX + c * cellW;
            int ax = cellX;   // arrows on the LEFT, value to their right
            g.text(font, Component.literal(SPIN_LABELS[id]), cellX, rowY, 0xFFCCCCCC);
            boolean upHov = vmx >= ax && vmx < ax + 9 && vmy >= ctrlY - 1 && vmy < ctrlY + 7;
            boolean dnHov = vmx >= ax && vmx < ax + 9 && vmy >= ctrlY + 7 && vmy < ctrlY + 15;
            g.fill(ax, ctrlY - 1, ax + 9, ctrlY + 7,  upHov ? 0xFF666666 : 0xFF3A3A3A);
            g.fill(ax, ctrlY + 7, ax + 9, ctrlY + 15, dnHov ? 0xFF666666 : 0xFF3A3A3A);
            drawUpArrow(g, ax + 4, ctrlY + 3, 0xFFFFFFFF);
            drawDownArrow(g, ax + 4, ctrlY + 11, 0xFFFFFFFF);
            g.text(font, Component.literal(spinValue(id)), ax + 13, ctrlY + 1, 0xFFFFFFFF);
        }
    }

    private boolean spinnerRowClick(double mx, double my, int startId, int n, int rowY) {
        int cellW = innerW / n;
        int ctrlY = rowY + 10;
        for (int c = 0; c < n; c++) {
            int ax = innerX + c * cellW;
            if (mx >= ax && mx < ax + 9) {
                if (my >= ctrlY - 1 && my < ctrlY + 7)  { spinAdjust(startId + c, 1);  return true; }
                if (my >= ctrlY + 7 && my < ctrlY + 15) { spinAdjust(startId + c, -1); return true; }
            }
        }
        return false;
    }

    private String spinValue(int id) {
        return switch (id) {
            case 0 -> String.format("%.1fx", tempScale);
            case 1 -> String.format("%.1fx", tempTextScale);
            case 2 -> String.valueOf(tempIconGap);
            case 3 -> String.valueOf(tempLabelPad);
            case 4 -> String.valueOf(tempValuePad);
            case 5 -> String.valueOf(tempEmptyLabelWidth);
            case 6 -> tempSyncInterval + "s";
            case 7 -> Math.round(tempThresholdWarning * 100) + "%";
            case 8 -> Math.round(tempThresholdCritical * 100) + "%";
            default -> Math.round(tempHudOpacity * 100) + "%";
        };
    }

    private void spinAdjust(int id, int dir) {
        switch (id) {
            case 0 -> tempScale        = clampF(Math.round((tempScale + dir * 0.1f) * 10) / 10f, 0.1f, 3.0f);
            case 1 -> tempTextScale    = clampF(Math.round((tempTextScale + dir * 0.1f) * 10) / 10f, 0.5f, 2.0f);
            case 2 -> tempIconGap         = (int) clampF(tempIconGap  + dir, 0, 20);
            case 3 -> tempLabelPad        = (int) clampF(tempLabelPad + dir, 0, 20);
            case 4 -> tempValuePad        = (int) clampF(tempValuePad + dir, 0, 20);
            case 5 -> tempEmptyLabelWidth = (int) clampF(tempEmptyLabelWidth + dir, 0, 20);
            case 6 -> tempSyncInterval    = (int) clampF(tempSyncInterval + dir, 1, 60);
            case 7 -> tempThresholdWarning  = clampF(Math.round((tempThresholdWarning + dir * 0.05f) * 20) / 20f, 0f, 1f);
            case 8 -> tempThresholdCritical = clampF(Math.round((tempThresholdCritical + dir * 0.05f) * 20) / 20f, 0f, 1f);
            case 9 -> tempHudOpacity        = clampF(Math.round((tempHudOpacity + dir * 0.05f) * 20) / 20f, 0f, 1f);
        }
    }

    private static float clampF(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    // Arrows/× drawn as pixel triangles rather than font glyphs — renders identically on every
    // MC version and loader (some versions rasterize the ↑/↓/× glyphs oddly). Centered on (cx, cy).
    private static void drawUpArrow(GuiGraphicsExtractor g, int cx, int cy, int color) {
        for (int r = 0; r < 3; r++) g.fill(cx - r, cy - 1 + r, cx + r + 1, cy + r, color);
    }
    private static void drawDownArrow(GuiGraphicsExtractor g, int cx, int cy, int color) {
        for (int r = 0; r < 3; r++) g.fill(cx - (2 - r), cy - 1 + r, cx + (2 - r) + 1, cy + r, color);
    }
    /** A small diagonal pencil: yellow shaft, pale tip at the lower left. */
    private static void drawPencil(GuiGraphicsExtractor g, int cx, int cy) {
        for (int i = -1; i <= 3; i++) {
            g.fill(cx + i - 1, cy - i, cx + i + 1, cy - i + 1, 0xFFFFAA00);
        }
        g.fill(cx - 3, cy + 2, cx - 1, cy + 3, 0xFFDDDDDD);
    }

    private static void drawPlus(GuiGraphicsExtractor g, int cx, int cy, int color) {
        g.fill(cx - 2, cy, cx + 3, cy + 1, color);
        g.fill(cx, cy - 2, cx + 1, cy + 3, color);
    }
    private static void drawX(GuiGraphicsExtractor g, int cx, int cy, int color) {
        for (int i = -2; i <= 2; i++) {
            g.fill(cx + i, cy + i, cx + i + 1, cy + i + 1, color);
            g.fill(cx + i, cy - i, cx + i + 1, cy - i + 1, color);
        }
    }

    private void applyToConfig() {
        NixStatsConfig cfg = NixStatsConfig.get();
        cfg.sidebarTitle       = tempTitle != null ? tempTitle : "nixStats";
        cfg.scale              = tempScale;
        cfg.textScale          = tempTextScale;
        cfg.iconGap            = tempIconGap;
        cfg.labelPad           = tempLabelPad;
        cfg.valuePad           = tempValuePad;
        cfg.emptyLabelWidth    = tempEmptyLabelWidth;
        cfg.abbreviateValues   = tempAbbreviateValues;
        cfg.syncInterval       = tempSyncInterval;
        cfg.colorRested        = tempColorRested;
        cfg.colorWarning       = tempColorWarning;
        cfg.colorCritical      = tempColorCritical;
        cfg.thresholdWarning   = tempThresholdWarning;
        cfg.thresholdCritical  = tempThresholdCritical;
        cfg.hudOpacity         = tempHudOpacity;
        cfg.statNameMode       = tempStatNameMode;
        cfg.stats              = deepCopy(tempStats);
    }

    private static Component valuesButtonLabel() {
        return Component.literal(tempAbbreviateValues ? "Values: Short" : "Values: Full");
    }

    private static Component namesButtonLabel() {
        return Component.literal(tempStatNameMode.caption());
    }

    private NixStatsConfig buildTempConfig() {
        NixStatsConfig tmp = new NixStatsConfig();
        tmp.sidebarTitle      = tempTitle != null ? tempTitle : "nixStats";
        tmp.scale             = tempScale;
        tmp.textScale         = tempTextScale;
        tmp.iconGap           = tempIconGap;
        tmp.labelPad          = tempLabelPad;
        tmp.valuePad          = tempValuePad;
        tmp.emptyLabelWidth   = tempEmptyLabelWidth;
        tmp.abbreviateValues  = tempAbbreviateValues;
        tmp.syncInterval      = tempSyncInterval;
        tmp.colorRested       = tempColorRested;
        tmp.colorWarning      = tempColorWarning;
        tmp.colorCritical     = tempColorCritical;
        tmp.thresholdWarning  = tempThresholdWarning;
        tmp.thresholdCritical = tempThresholdCritical;
        tmp.hudOpacity        = tempHudOpacity;
        tmp.statNameMode      = tempStatNameMode;
        tmp.sessionView       = NixStatsConfig.get().sessionView;   // set by hotkey, not on this screen
        tmp.stats             = deepCopy(tempStats);
        return tmp;
    }

    private static List<StatEntry> deepCopy(List<StatEntry> src) {
        if (src == null) return new ArrayList<>();
        List<StatEntry> copy = new ArrayList<>();
        for (StatEntry e : src) copy.add(e.copy());
        return copy;
    }

    private static int findSwatch(int color) {
        for (int i = 0; i < PRESET_COLORS.length; i++)
            if (PRESET_COLORS[i] == color) return i;
        return -1;
    }

    private String truncateLabel(String label, int maxPx) {
        if (label == null || maxPx <= 0) return "";
        if (font.width(label) <= maxPx) return label;
        String t = label;
        while (!t.isEmpty() && font.width(t + "..") > maxPx)
            t = t.substring(0, t.length() - 1);
        return t + "..";
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
