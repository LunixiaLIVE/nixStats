package net.lunix.nixstats.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * A vertical scrollbar for a list that scrolls by whole rows: draws the track and thumb,
 * and turns a click or drag on it into a row offset. The owner keeps the offset; this only
 * remembers where the bar is and, while dragging, where on the thumb it was grabbed.
 * Call {@link #set} with the list's current numbers before drawing or handling the mouse.
 */
final class Scrollbar {

    private static final int W        = 4;
    private static final int MIN_THUMB = 10;
    private static final int HIT_PAD  = 2;    // extra pixels either side that still catch a click

    private int x, y, h, visible, total;
    private double grab = -1;                 // mouse y minus thumb top while dragging; -1 = not dragging

    /** Where the track is, and how many rows fit / exist. */
    void set(int x, int y, int h, int visible, int total) {
        this.x = x;
        this.y = y;
        this.h = h;
        this.visible = visible;
        this.total = total;
    }

    int maxOffset() { return Math.max(0, total - visible); }

    /** Draw it, only when the list is longer than what fits. */
    void draw(GuiGraphicsExtractor g, int offset) {
        if (maxOffset() == 0) return;
        int th = thumbH();
        int ty = thumbY(offset, th);
        g.fill(x, y, x + W, y + h, 0xFF444444);
        g.fill(x, ty, x + W, ty + th, 0xFFAAAAAA);
    }

    /**
     * A left press. On the thumb it grabs it where clicked; elsewhere on the track it jumps
     * the thumb's middle to the mouse. Returns the new offset, or -1 if the press missed the bar.
     */
    int press(double mx, double my, int offset) {
        if (maxOffset() == 0 || mx < x - HIT_PAD || mx >= x + W + HIT_PAD || my < y || my >= y + h) return -1;
        int th = thumbH();
        int ty = thumbY(offset, th);
        grab = (my >= ty && my < ty + th) ? my - ty : th / 2.0;
        return drag(my);
    }

    boolean dragging() { return grab >= 0; }

    /** The offset that puts the grabbed point of the thumb under the mouse. */
    int drag(double my) {
        int th   = thumbH();
        int room = h - th;
        if (room <= 0) return 0;
        double frac = (my - grab - y) / room;
        return (int) Math.round(Math.max(0, Math.min(1, frac)) * maxOffset());
    }

    void release() { grab = -1; }

    private int thumbH() { return Math.min(h, Math.max(MIN_THUMB, h * visible / Math.max(1, total))); }

    private int thumbY(int offset, int th) {
        int max = maxOffset();
        return y + (max > 0 ? (h - th) * offset / max : 0);
    }
}
