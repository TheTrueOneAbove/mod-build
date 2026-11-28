package com.trueoneabove.client;

import com.trueoneabove.TOAConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.IModInfo;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Alt menu: every installed mod, plus this mod's settings. Frame-rate independent animations throughout. */
public class ModMenuScreen extends Screen {
    private static final int ROW_H = 30;
    private static final int CFG_H = 38;
    private static final int C_PANEL = 0x131722;
    private static final int C_CARD = 0x1B2030;
    private static final int C_ACCENT = 0xFFC83C;
    private static final int C_TEXT = 0xF2F4FA;
    private static final int C_SUB = 0x8B93A8;

    private enum Tab { MODS, CONFIG }

    private Tab tab = Tab.MODS;
    private final List<IModInfo> all = new ArrayList<>();
    private final List<IModInfo> shown = new ArrayList<>();
    private float[] hover = new float[0];
    private int selected = -1;

    private EditBox search;
    private String lastSearch = "";

    // layout
    private int px, py, pw, ph, listX, listY, listW, listH, detX, detW;

    // animation state
    private long lastNanos = System.nanoTime();
    private float open = 0f;
    private float tabX = -1f;
    private float scroll = 0f, scrollTarget = 0f;
    private final float[] toggleAnim = new float[3];
    private boolean draggingScrollbar = false;
    private int draggingSlider = -1;
    private int mouseXs, mouseYs;

    public ModMenuScreen() {
        super(Component.literal("TheTrueOneAbove"));
        for (IModInfo info : ModList.get().getMods()) all.add(info);
        all.sort(Comparator.comparing(i -> i.getDisplayName().toLowerCase(Locale.ROOT)));
        shown.addAll(all);
        hover = new float[all.size()];
        toggleAnim[0] = TOAConfig.CINEMATIC_CAMERA.get() ? 1f : 0f;
        toggleAnim[1] = TOAConfig.SHOW_HALO.get() ? 1f : 0f;
        toggleAnim[2] = TOAConfig.FLASH_EFFECTS.get() ? 1f : 0f;
    }

    // ------------------------------------------------------------------ setup

    @Override
    protected void init() {
        pw = Math.min(width - 40, 600);
        ph = Math.min(height - 40, 360);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        listX = px + 14;
        listY = py + 104;
        listH = ph - 104 - 14;
        listW = (int) ((pw - 28) * 0.54f);
        detX = listX + listW + 10;
        detW = px + pw - 14 - detX;

        String keep = search != null ? search.getValue() : "";
        search = new EditBox(font, listX + 8, py + 74 + 5, listW - 16, 12, Component.literal("Search"));
        search.setBordered(false);
        search.setHint(Component.literal("Search mods...").withStyle(ChatFormatting.DARK_GRAY));
        search.setTextColor(C_TEXT);
        search.setValue(keep);
        search.setResponder(s -> refilter());
        addRenderableWidget(search);
    }

    private void refilter() {
        String q = search.getValue().trim().toLowerCase(Locale.ROOT);
        if (q.equals(lastSearch)) return;
        lastSearch = q;
        IModInfo prev = selected >= 0 && selected < shown.size() ? shown.get(selected) : null;
        shown.clear();
        for (IModInfo i : all) {
            if (q.isEmpty() || i.getDisplayName().toLowerCase(Locale.ROOT).contains(q)
                    || i.getModId().toLowerCase(Locale.ROOT).contains(q)) shown.add(i);
        }
        selected = prev == null ? -1 : shown.indexOf(prev);
        scrollTarget = 0f;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // ------------------------------------------------------------------ helpers

    private static float approach(float cur, float target, float dt, float speed) {
        return cur + (target - cur) * (1f - (float) Math.exp(-speed * dt));
    }

    private static int col(int rgb, float a) {
        int ia = Mth.clamp((int) (a * 255f), 5, 255);
        return (ia << 24) | (rgb & 0xFFFFFF);
    }

    private static void rr(GuiGraphics g, int x, int y, int w, int h, int r, int c) {
        r = Math.min(r, Math.min(w, h) / 2);
        for (int dy = 0; dy < r; dy++) {
            double d = r - dy - 0.5;
            int inset = (int) Math.round(r - Math.sqrt(r * r - d * d));
            g.fill(x + inset, y + dy, x + w - inset, y + dy + 1, c);
            g.fill(x + inset, y + h - 1 - dy, x + w - inset, y + h - dy, c);
        }
        g.fill(x, y + r, x + w, y + h - r, c);
    }

    private String clip(String s, int maxW) {
        return font.plainSubstrByWidth(s, maxW);
    }

    private float contentHeight() { return shown.size() * ROW_H; }

    private float maxScroll() { return Math.max(0f, contentHeight() - listH); }

    // ------------------------------------------------------------------ render

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - lastNanos) / 1.0e9f);
        lastNanos = now;
        mouseXs = mouseX; mouseYs = mouseY;

        open = approach(open, 1f, dt, 11f);
        float e = Fx.easeOutCubic(Math.min(1f, open * 1.02f));
        scrollTarget = Mth.clamp(scrollTarget, 0f, maxScroll());
        scroll = approach(scroll, scrollTarget, dt, 16f);
        if (Math.abs(scroll - scrollTarget) < 0.05f) scroll = scrollTarget;

        float tabTarget = tab == Tab.MODS ? px + 18 : px + 18 + 74;
        tabX = tabX < 0 ? tabTarget : approach(tabX, tabTarget, dt, 18f);

        // dim background with a soft vignette
        g.fill(0, 0, width, height, col(0x05070C, 0.66f * e));
        g.fillGradient(0, 0, width, height / 3, col(0x000000, 0.25f * e), col(0x000000, 0f));

        g.pose().pushPose();
        float sc = 0.965f + 0.035f * e;
        g.pose().translate(width / 2f, height / 2f + (1f - e) * 12f, 0f);
        g.pose().scale(sc, sc, 1f);
        g.pose().translate(-width / 2f, -height / 2f, 0f);

        // panel
        rr(g, px - 2, py - 2, pw + 4, ph + 4, 9, col(C_ACCENT, 0.10f * e));
        rr(g, px, py, pw, ph, 8, col(C_PANEL, 0.97f * e));
        g.fill(px + 12, py + 66, px + pw - 12, py + 67, col(0xFFFFFF, 0.06f * e));

        // header
        g.drawString(font, Component.literal("TheTrueOneAbove").withStyle(ChatFormatting.BOLD),
                px + 18, py + 14, col(C_ACCENT, e), false);
        g.drawString(font, "Installed mods and settings", px + 18, py + 28, col(C_SUB, e), false);
        String count = all.size() + " mods loaded";
        g.drawString(font, count, px + pw - 18 - font.width(count), py + 20, col(C_SUB, e), false);

        // tabs
        drawTab(g, "Mods", px + 18, Tab.MODS, e);
        drawTab(g, "Config", px + 18 + 74, Tab.CONFIG, e);
        g.fill((int) tabX, py + 62, (int) tabX + 56, py + 64, col(C_ACCENT, e));

        if (tab == Tab.MODS) renderMods(g, mouseX, mouseY, dt, e);
        else renderConfig(g, mouseX, mouseY, dt, e);

        // footer hint
        String hint = "Alt or Esc to close";
        g.drawString(font, hint, px + pw - 18 - font.width(hint), py + ph - 12, col(C_SUB, 0.6f * e), false);

        search.visible = tab == Tab.MODS;
        search.active = tab == Tab.MODS;
        super.render(g, mouseX, mouseY, partialTick);
        g.pose().popPose();
    }

    private void drawTab(GuiGraphics g, String label, int x, Tab t, float e) {
        boolean active = tab == t;
        boolean hov = mouseXs >= x && mouseXs < x + 56 && mouseYs >= py + 42 && mouseYs < py + 66;
        int c = active ? C_TEXT : (hov ? 0xC8CDDC : C_SUB);
        g.drawString(font, label, x + (56 - font.width(label)) / 2, py + 48, col(c, e), false);
    }

    private void renderMods(GuiGraphics g, int mx, int my, float dt, float e) {
        // search field
        rr(g, listX, py + 74, listW, 22, 5, col(C_CARD, e));

        int clipX1 = listX + listW, clipY0 = listY, clipY1 = listY + listH;
        g.enableScissor(listX, clipY0, clipX1, clipY1);
        int hoverIdx = -1;
        if (mx >= listX && mx < listX + listW - 8 && my >= listY && my < clipY1) {
            hoverIdx = (int) ((my - listY + scroll) / ROW_H);
        }
        for (int i = 0; i < shown.size(); i++) {
            int ry = listY + i * ROW_H - Math.round(scroll);
            if (ry + ROW_H < clipY0 || ry > clipY1) continue;
            if (i < hover.length) hover[i] = approach(hover[i], i == hoverIdx ? 1f : 0f, dt, 20f);
            float hv = i < hover.length ? hover[i] : 0f;
            boolean sel = i == selected;
            int bg = sel ? col(C_ACCENT, 0.16f * e) : col(C_CARD, (0.35f + 0.65f * hv) * e);
            rr(g, listX, ry + 1, listW - 8, ROW_H - 3, 5, bg);
            if (sel) g.fill(listX, ry + 7, listX + 2, ry + ROW_H - 9, col(C_ACCENT, e));
            IModInfo info = shown.get(i);
            int tx = listX + 11 + Math.round(hv * 2f);
            g.drawString(font, clip(info.getDisplayName(), listW - 40), tx, ry + 5, col(C_TEXT, e), false);
            g.drawString(font, clip(info.getModId() + "  ·  " + info.getVersion(), listW - 40), tx, ry + 16, col(C_SUB, e), false);
        }
        g.disableScissor();

        // scrollbar
        if (maxScroll() > 0f) {
            int trackX = listX + listW - 5;
            float frac = listH / contentHeight();
            int barH = Math.max(24, (int) (listH * frac));
            int barY = listY + (int) ((listH - barH) * (scroll / maxScroll()));
            rr(g, trackX, listY, 3, listH, 1, col(0xFFFFFF, 0.05f * e));
            rr(g, trackX, barY, 3, barH, 1, col(draggingScrollbar ? C_ACCENT : 0x6B7388, e));
        }
        if (shown.isEmpty()) {
            g.drawString(font, "No mods match.", listX + 12, listY + 10, col(C_SUB, e), false);
        }

        // detail pane
        rr(g, detX, py + 74, detW, ph - 74 - 14, 6, col(C_CARD, e));
        if (selected >= 0 && selected < shown.size()) renderDetail(g, shown.get(selected), e);
        else g.drawString(font, "Select a mod to see details.", detX + 14, py + 90, col(C_SUB, e), false);
    }

    private void renderDetail(GuiGraphics g, IModInfo info, float e) {
        int x = detX + 14, y = py + 88, w = detW - 28;
        g.drawString(font, Component.literal(clip(info.getDisplayName(), w)).withStyle(ChatFormatting.BOLD),
                x, y, col(C_TEXT, e), false);
        y += 14;
        g.drawString(font, clip("ID: " + info.getModId() + "   v" + info.getVersion(), w), x, y, col(C_ACCENT, e), false);
        y += 14;
        try {
            String authors = info.getConfigElement("authors").map(Object::toString).orElse("");
            if (!authors.isBlank()) {
                g.drawString(font, clip("By " + authors, w), x, y, col(C_SUB, e), false);
                y += 12;
            }
        } catch (RuntimeException ignored) { }
        try {
            String file = info.getOwningFile().getFile().getFileName();
            g.drawString(font, clip(file, w), x, y, col(C_SUB, e), false);
            y += 14;
        } catch (RuntimeException ignored) { }

        g.fill(x, y, x + w, y + 1, col(0xFFFFFF, 0.06f * e));
        y += 8;
        String desc = info.getDescription() == null ? "" : info.getDescription().trim();
        if (desc.isEmpty()) desc = "No description provided.";
        List<FormattedCharSequence> lines = font.split(Component.literal(desc), w);
        int maxY = py + ph - 24;
        for (FormattedCharSequence line : lines) {
            if (y + 9 > maxY) break;
            g.drawString(font, line, x, y, col(0xC9CEDB, e), false);
            y += 11;
        }
    }

    // ------------------------------------------------------------------ config tab

    private int cfgX() { return px + 18; }
    private int cfgW() { return pw - 36; }
    private int cfgY(int i) { return py + 78 + i * (CFG_H + 4); }

    private void renderConfig(GuiGraphics g, int mx, int my, float dt, float e) {
        String[] names = {"Cinematic camera", "Golden halo", "Flashing effects"};
        String[] descs = {"Front-facing camera during Let there be light.",
                "Show the halo while ascending.",
                "Impact frames and screen flashes. Turn off if flashing bothers you."};
        boolean[] values = {TOAConfig.CINEMATIC_CAMERA.get(), TOAConfig.SHOW_HALO.get(), TOAConfig.FLASH_EFFECTS.get()};
        for (int i = 0; i < 3; i++) {
            int y = cfgY(i);
            boolean hov = mx >= cfgX() && mx < cfgX() + cfgW() && my >= y && my < y + CFG_H;
            rr(g, cfgX(), y, cfgW(), CFG_H, 6, col(C_CARD, (hov ? 1f : 0.8f) * e));
            g.drawString(font, names[i], cfgX() + 14, y + 8, col(C_TEXT, e), false);
            g.drawString(font, clip(descs[i], cfgW() - 90), cfgX() + 14, y + 21, col(C_SUB, e), false);
            toggleAnim[i] = approach(toggleAnim[i], values[i] ? 1f : 0f, dt, 16f);
            int tx = cfgX() + cfgW() - 14 - 34, ty = y + (CFG_H - 16) / 2;
            float t = toggleAnim[i];
            int track = lerpColor(0x3A4156, C_ACCENT, t);
            rr(g, tx, ty, 34, 16, 8, col(track, e));
            int kx = tx + 2 + Math.round(t * 18f);
            rr(g, kx, ty + 2, 12, 12, 6, col(0xFFFFFF, e));
        }
        renderSlider(g, 3, "Screen shake", TOAConfig.SHAKE.get().floatValue(), mx, my, e);
        renderSlider(g, 4, "Particle density", TOAConfig.PARTICLES.get().floatValue(), mx, my, e);
    }

    private static int lerpColor(int a, int b, float t) {
        int r = (int) Mth.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
        int gg = (int) Mth.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
        int bl = (int) Mth.lerp(t, a & 255, b & 255);
        return (r << 16) | (gg << 8) | bl;
    }

    private int sliderX() { return cfgX() + cfgW() - 14 - 150; }

    private void renderSlider(GuiGraphics g, int idx, String name, float v, int mx, int my, float e) {
        int y = cfgY(idx);
        boolean hov = mx >= cfgX() && mx < cfgX() + cfgW() && my >= y && my < y + CFG_H;
        rr(g, cfgX(), y, cfgW(), CFG_H, 6, col(C_CARD, (hov || draggingSlider == idx ? 1f : 0.8f) * e));
        g.drawString(font, name, cfgX() + 14, y + 8, col(C_TEXT, e), false);
        g.drawString(font, Math.round(v * 100f) + "%", cfgX() + 14, y + 21, col(C_SUB, e), false);
        int sx = sliderX(), sy = y + CFG_H / 2 - 2;
        rr(g, sx, sy, 150, 4, 2, col(0x3A4156, e));
        rr(g, sx, sy, Math.max(4, (int) (150 * v)), 4, 2, col(C_ACCENT, e));
        int kx = sx + (int) (150 * v) - 5;
        rr(g, kx, sy - 4, 10, 12, 5, col(0xFFFFFF, e));
    }

    private void setSlider(int idx, double mx) {
        double v = Mth.clamp((mx - sliderX()) / 150.0, 0.0, 1.0);
        v = Math.round(v * 100.0) / 100.0;
        save(idx == 3 ? TOAConfig.SHAKE : TOAConfig.PARTICLES, v);
    }

    private static <T> void save(ForgeConfigSpec.ConfigValue<T> cv, T value) {
        try {
            cv.set(value);
            cv.save();
        } catch (RuntimeException ignored) { }
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_LEFT_ALT || keyCode == GLFW.GLFW_KEY_RIGHT_ALT) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            if (my >= py + 42 && my < py + 66) {
                if (mx >= px + 18 && mx < px + 74) { tab = Tab.MODS; return true; }
                if (mx >= px + 18 + 74 && mx < px + 18 + 74 + 56) { tab = Tab.CONFIG; return true; }
            }
            if (tab == Tab.MODS) {
                if (maxScroll() > 0f && mx >= listX + listW - 9 && mx < listX + listW && my >= listY && my < listY + listH) {
                    draggingScrollbar = true;
                    dragScrollbarTo(my);
                    return true;
                }
                if (mx >= listX && mx < listX + listW - 8 && my >= listY && my < listY + listH) {
                    int idx = (int) ((my - listY + scroll) / ROW_H);
                    if (idx >= 0 && idx < shown.size()) selected = idx;
                    return true;
                }
            } else {
                for (int i = 0; i < 5; i++) {
                    int y = cfgY(i);
                    if (mx >= cfgX() && mx < cfgX() + cfgW() && my >= y && my < y + CFG_H) {
                        if (i == 0) save(TOAConfig.CINEMATIC_CAMERA, !TOAConfig.CINEMATIC_CAMERA.get());
                        else if (i == 1) save(TOAConfig.SHOW_HALO, !TOAConfig.SHOW_HALO.get());
                        else if (i == 2) save(TOAConfig.FLASH_EFFECTS, !TOAConfig.FLASH_EFFECTS.get());
                        else if (mx >= sliderX() - 8) { draggingSlider = i; setSlider(i, mx); }
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private void dragScrollbarTo(double my) {
        float frac = listH / contentHeight();
        int barH = Math.max(24, (int) (listH * frac));
        float t = (float) ((my - listY - barH / 2.0) / (listH - barH));
        float target = Mth.clamp(t, 0f, 1f) * maxScroll();
        scrollTarget = target;
        scroll = target;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (draggingScrollbar) { dragScrollbarTo(my); return true; }
        if (draggingSlider >= 0) { setSlider(draggingSlider, mx); return true; }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        draggingScrollbar = false;
        draggingSlider = -1;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (tab == Tab.MODS) {
            scrollTarget = Mth.clamp(scrollTarget - (float) delta * ROW_H * 1.6f, 0f, maxScroll());
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }
}
