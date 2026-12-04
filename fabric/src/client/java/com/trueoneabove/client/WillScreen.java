package com.trueoneabove.client;

import com.trueoneabove.Packets;
import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Locale;

/**
 * The Will of JayRSky menu: pick a dimension (vanilla, JayRSky, every wonderland.jar dimension, any modded one),
 * an area and where to take it from, then bring that land into the chunks around you. Doesn't pause the game,
 * so the white hole keeps pouring light behind it.
 */
public class WillScreen extends Screen {
    private static final int ROW = 24;
    private static final int C_ACCENT = 0xBFE8FF, C_TEXT = 0xF8FAFF, C_SUB = 0xB4C0D8, C_WARN = 0xFFB4A0;

    private final boolean full;
    private final List<String> dims;
    private final String[] names, tags;
    private int selected = -1, area, hover = -1;
    private boolean spawn, sent;
    private float open, scroll, scrollTarget;
    private long last = System.nanoTime();
    private int px, py, pw, ph, lx, ly, lw, lh, ox, ow;

    public WillScreen(boolean full, List<String> dims) {
        super(Component.literal("The Will of JayRSky"));
        this.full = full;
        this.dims = dims;
        names = new String[dims.size()];
        tags = new String[dims.size()];
        for (int i = 0; i < dims.size(); i++) {
            String id = dims.get(i);
            int c = id.indexOf(':');
            String ns = c < 0 ? "minecraft" : id.substring(0, c), path = c < 0 ? id : id.substring(c + 1);
            StringBuilder sb = new StringBuilder();
            for (String part : path.split("[_/]")) {
                if (part.isEmpty()) continue;
                if (sb.length() > 0) sb.append(' ');
                sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
            names[i] = ns.equals(TrueOneAboveMod.MODID) && path.equals("jayrsky") ? "JayRSky" : sb.toString();
            tags[i] = ns.equals("minecraft") ? "Vanilla" : ns.equals("the_wonderland") ? "wonderland.jar"
                    : ns.equals(TrueOneAboveMod.MODID) ? "TheTrueOneAbove" : ns.toLowerCase(Locale.ROOT);
        }
    }

    @Override
    protected void init() {
        pw = Math.min(width - 24, 540);
        ph = Math.min(height - 24, 300);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        lx = px + 12;
        ly = py + 52;
        lw = (int) ((pw - 24) * 0.5f);
        lh = ph - 52 - 12;
        ox = lx + lw + 12;
        ow = px + pw - 12 - ox;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private static int col(int rgb, float a) {
        return (Mth.clamp((int) (a * 255f), 5, 255) << 24) | (rgb & 0xFFFFFF);
    }

    private static void rr(GuiGraphicsExtractor g, int x, int y, int w, int h, int c) {
        g.fill(x + 1, y, x + w - 1, y + 1, c);
        g.fill(x, y + 1, x + w, y + h - 1, c);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, c);
    }

    private float maxScroll() { return Math.max(0f, dims.size() * ROW - lh); }

    // option rows on the right
    private int optY(int i) { return ly + 4 + i * 44; }
    private int pillW() { return (ow - 6) / 2; }
    private int btnY() { return py + ph - 12 - 26; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - last) / 1.0e9f);
        last = now;
        open += (1f - open) * (1f - (float) Math.exp(-10f * dt));
        scrollTarget = Mth.clamp(scrollTarget, 0f, maxScroll());
        scroll += (scrollTarget - scroll) * (1f - (float) Math.exp(-16f * dt));
        float e = Fx.easeOutCubic(open);
        hover = (mx >= lx && mx < lx + lw && my >= ly && my < ly + lh) ? (int) ((my - ly + scroll) / ROW) : -1;
        float t = (System.currentTimeMillis() % 100000L) / 50f;

        ((Runnable) () -> {
            g.fill(0, 0, width, height, col(0x02040A, 0.45f * e));
            // glass panel with a soft white bloom: the white hole's light leaking into the UI
            g.fillGradient(px, py, px + pw, py + ph, col(0x101A30, 0.78f * e), col(0x0A1020, 0.86f * e));
            g.fillGradient(px + 1, py + 1, px + pw - 1, py + 40, col(0xFFFFFF, (0.16f + 0.04f * Mth.sin(t * 0.1f)) * e), 0x00FFFFFF);
            g.fill(px, py, px + pw, py + 1, col(0xFFFFFF, 0.5f * e));
            g.fill(px, py + ph - 1, px + pw, py + ph, col(0xFFFFFF, 0.15f * e));
            g.fill(px, py, px + 1, py + ph, col(0xFFFFFF, 0.2f * e));
            g.fill(px + pw - 1, py, px + pw, py + ph, col(0xFFFFFF, 0.2f * e));

            // dimension list
            rr(g, lx, ly, lw, lh, col(0xFFFFFF, 0.05f * e));
            int off = Math.round(scroll);
            g.enableScissor(lx, ly, lx + lw, ly + lh);
            int first = Math.max(0, off / ROW), lastRow = Math.min(dims.size() - 1, (off + lh) / ROW);
            for (int i = first; i <= lastRow; i++) {
                int ry = ly + i * ROW - off;
                boolean sel = i == selected;
                if (sel || i == hover) rr(g, lx + 2, ry + 1, lw - 10, ROW - 2, sel ? col(C_ACCENT, 0.28f * e) : col(0xFFFFFF, 0.09f * e));
                if (sel) g.fill(lx + 2, ry + 5, lx + 4, ry + ROW - 5, col(0xFFFFFF, e));
            }
            for (int i = first; i <= lastRow; i++) {
                int ry = ly + i * ROW - off;
                g.text(font, font.plainSubstrByWidth(names[i], lw - 24), lx + 10, ry + 4, col(C_TEXT, e), false);
                g.text(font, tags[i], lx + 10, ry + 14, col(tags[i].equals("wonderland.jar") ? 0xD9A6FF : C_SUB, 0.85f * e), false);
            }
            g.disableScissor();
            if (dims.isEmpty()) g.text(font, "No other dimensions loaded.", lx + 10, ly + 10, col(C_SUB, e), false);
            if (maxScroll() > 0f) {
                int bh = Math.max(20, (int) (lh * (lh / (float) (dims.size() * ROW))));
                int by = ly + (int) ((lh - bh) * (scroll / maxScroll()));
                g.fill(lx + lw - 5, by, lx + lw - 2, by + bh, col(0xFFFFFF, 0.5f * e));
            }

            // options
            for (int row = 0; row < 2; row++) {
                int y = optY(row) + 12;
                for (int k = 0; k < 2; k++) {
                    boolean on = row == 0 ? area == k : (spawn == (k == 1));
                    boolean locked = row == 0 && k == 1 && !full;
                    int x = ox + k * (pillW() + 6);
                    boolean hov = mx >= x && mx < x + pillW() && my >= y && my < y + 18;
                    rr(g, x, y, pillW(), 18, locked ? col(0xFFFFFF, 0.04f * e)
                            : on ? col(C_ACCENT, 0.45f * e) : col(0xFFFFFF, (hov ? 0.14f : 0.07f) * e));
                }
            }
            boolean ready = selected >= 0;
            int by = btnY();
            boolean bh = ready && mx >= ox && mx < ox + ow && my >= by && my < by + 26;
            float glow = ready ? 0.55f + 0.2f * Mth.sin(t * 0.15f) + (bh ? 0.2f : 0f) : 0.08f;
            rr(g, ox, by, ow, 26, col(0xFFFFFF, glow * e));

            // ---- text
            g.pose().pushMatrix();
            g.pose().translate(px + 14, py + 10);
            g.pose().scale(1.6f, 1.6f);
            g.text(font, "THE WILL OF JAYRSKY", 0, 0, col(0xFFFFFF, e), true);
            g.pose().popMatrix();
            g.text(font, "Choose a dimension. Its land will be brought here.", px + 14, py + 30, col(C_SUB, e), false);

            g.text(font, "Area", ox, optY(0), col(C_TEXT, e), false);
            g.text(font, "Take it from", ox, optY(1), col(C_TEXT, e), false);
            String[][] labels = {{"1 chunk", full ? "3 x 3 chunks" : "3 x 3 (locked)"}, {"Same spot", "Its spawn"}};
            for (int row = 0; row < 2; row++) {
                int y = optY(row) + 12;
                for (int k = 0; k < 2; k++) {
                    int x = ox + k * (pillW() + 6);
                    boolean locked = row == 0 && k == 1 && !full;
                    String s = labels[row][k];
                    g.text(font, s, x + (pillW() - font.width(s)) / 2, y + 5, col(locked ? C_SUB : C_TEXT, (locked ? 0.6f : 1f) * e), false);
                }
            }
            int wy = optY(2) + 2;
            g.text(font, font.plainSubstrByWidth("Overwrites the land around you.", ow), ox, wy, col(C_WARN, e), false);
            g.text(font, font.plainSubstrByWidth("This can't be undone.", ow), ox, wy + 11, col(C_WARN, 0.8f * e), false);
            if (!full) g.text(font, font.plainSubstrByWidth("Power of JayRSky: 1 chunk only.", ow), ox, wy + 24, col(C_SUB, e), false);
            String bt = ready ? "Bring " + names[selected] + " here" : "Select a dimension";
            bt = font.plainSubstrByWidth(bt, ow - 12);
            g.text(font, bt, ox + (ow - font.width(bt)) / 2, by + 9, ready ? col(0x0A1020, e) : col(C_SUB, e), false);
        }).run();
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent ev, boolean dbl) {
        double mx = ev.x(), my = ev.y();
        int button = ev.button();
        if (button != 0) return super.mouseClicked(ev, dbl);
        if (mx >= lx && mx < lx + lw && my >= ly && my < ly + lh) {
            int i = (int) ((my - ly + scroll) / ROW);
            if (i >= 0 && i < dims.size()) selected = i;
            return true;
        }
        for (int row = 0; row < 2; row++) {
            int y = optY(row) + 12;
            for (int k = 0; k < 2; k++) {
                int x = ox + k * (pillW() + 6);
                if (mx >= x && mx < x + pillW() && my >= y && my < y + 18) {
                    if (row == 0) { if (k == 0 || full) area = k; } else spawn = k == 1;
                    return true;
                }
            }
        }
        int by = btnY();
        if (selected >= 0 && mx >= ox && mx < ox + ow && my >= by && my < by + 26) {
            TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.WillBring(dims.get(selected), area, spawn));
            sent = true;
            onClose();
            return true;
        }
        return super.mouseClicked(ev, dbl);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double delta) {
        scrollTarget = Mth.clamp(scrollTarget - (float) delta * ROW * 1.5f, 0f, maxScroll());
        return true;
    }

    @Override
    public void removed() {
        if (!sent) {
            sent = true;
            TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.WillClose());
        }
        super.removed();
    }
}
