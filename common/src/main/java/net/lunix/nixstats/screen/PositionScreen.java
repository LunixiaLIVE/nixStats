package net.lunix.nixstats.screen;

import net.lunix.nixstats.NixStatsConfig;
import net.lunix.nixstats.StatSidebar;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class PositionScreen extends Screen {

    private final Screen parent;

    private int     hudX;
    private int     hudY;
    private boolean autoPos;            // true = saved as -1/-1, the frame follows the top-right corner
    private boolean dragging = false;
    private double  dragOffX;
    private double  dragOffY;

    public PositionScreen(Screen parent) {
        super(Component.literal("Set Position"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        NixStatsConfig cfg = NixStatsConfig.get();
        autoPos = cfg.posX < 0;
        if (autoPos) {
            resetToCorner();
        } else {
            // Keep a saved spot on screen if the window got smaller since it was set
            hudX = Math.max(0, Math.min(this.width  - frameW(), cfg.posX));
            hudY = Math.max(0, Math.min(this.height - frameH(), cfg.posY));
        }

        addRenderableWidget(Button.builder(Component.literal("Reset Position"), btn -> {
            autoPos = true;
            resetToCorner();
        }).bounds(this.width / 2 - 108, this.height - 26, 110, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Done"), btn -> {
            NixStatsConfig c = NixStatsConfig.get();
            c.posX = autoPos ? -1 : hudX;
            c.posY = autoPos ? -1 : hudY;
            NixStatsConfig.save();
            minecraft.setScreenAndShow(parent);
        }).bounds(this.width / 2 + 8, this.height - 26, 100, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        g.fill(0, 0, this.width, 18, 0xA0000000);
        g.centeredText(font, Component.literal("Drag the frame to reposition  |  ESC to cancel"),
                this.width / 2, 5, 0xFFFFFFFF);

        NixStatsConfig cfg = NixStatsConfig.get();
        StatSidebar.render(g, hudX, hudY, cfg.scale, cfg);

        if (overFrame(g.mouseX(), g.mouseY())) {
            g.fill(hudX, hudY, hudX + frameW(), hudY + frameH(), 0x30FFFFFF);
        }

        super.extractRenderState(g);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        if (!consumed && event.isLeftMouse() && overFrame(event.x(), event.y())) {
            dragging = true;
            dragOffX = event.x() - hudX;
            dragOffY = event.y() - hudY;
            return true;
        }
        return super.mouseClicked(event, consumed);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (dragging && event.isLeftMouse()) {
            autoPos = false;
            hudX = Math.max(0, Math.min(this.width  - frameW(), (int)(event.x() - dragOffX)));
            hudY = Math.max(0, Math.min(this.height - frameH(), (int)(event.y() - dragOffY)));
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.isLeftMouse()) dragging = false;
        return super.mouseReleased(event);
    }

    /** Esc lands here: leave without saving. */
    @Override
    public void onClose() {
        minecraft.setScreenAndShow(parent);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    /** Where the HUD sits when nothing is saved: 4px in from the top-right corner. */
    private void resetToCorner() {
        hudX = this.width - frameW() - StatSidebar.CORNER_MARGIN;
        hudY = StatSidebar.CORNER_MARGIN;
    }

    private int frameW() {
        NixStatsConfig c = NixStatsConfig.get();
        return StatSidebar.computeFrameWPx(c, font, minecraft, c.scale);
    }

    private int frameH() {
        NixStatsConfig c = NixStatsConfig.get();
        return StatSidebar.frameHPx(c, c.scale);
    }

    private boolean overFrame(double x, double y) {
        return x >= hudX && x < hudX + frameW() && y >= hudY && y < hudY + frameH();
    }
}
