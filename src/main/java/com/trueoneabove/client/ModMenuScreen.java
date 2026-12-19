package com.trueoneabove.client;

import com.trueoneabove.Packets;
import com.trueoneabove.TOAConfig;
import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.client.Minecraft;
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

/**
 * Alt menu. Optimised for few draw calls: everything is drawn in one managed batch, fills first and text
 * second, strings are measured/clipped once, and rounded corners cost 3 fills instead of ~10.
 */
public class ModMenuScreen extends Screen {
    private static final int ROW_H = 30;
    private static final int CFG_H = 38;
    private static final int C_PANEL = 0x0B1426;
    private static final int C_ACCENT = 0x8FD0FF;
    private static final int C_TEXT = 0xF8FAFF;
    private static final int C_SUB = 0xB8C6E2;
    private static final int TAB_W = 62;
    private static final Component TITLE_BOLD = Component.literal("TheTrueOneAbove").withStyle(ChatFormatting.BOLD);

    private enum Tab { MODS, CONFIG, SKY }

    /** One precomputed list row. */
    private static final class Row {
        final IModInfo info;
        final String key, name, sub;
        String cname = null, csub = null;
        float hover;

        Row(IModInfo info) {
            this.info = info;
            this.name = info.getDisplayName();
            this.sub = info.getModId() + "  ·  " + info.getVersion();
            this.key = (name + " " + info.getModId()).toLowerCase(Locale.ROOT);
        }
    }

    /** Cached text for the selected mod. */
    private static final class Detail {
        String title = "", idLine = "", fileLine = "";
        List<FormattedCharSequence> lines = List.of();
    }

    private Tab tab = Tab.MODS;
    private final List<Row> all = new ArrayList<>();
    private final List<Row> shown = new ArrayList<>();
    private int selected = -1;
    private Detail detail;

    private EditBox search;
    private String lastSearch = "";

    private int px, py, pw, ph, listX, listY, listW, listH, detX, detW;

    private long lastNanos = System.nanoTime();
    private float open = 0f;
    private float tabX = -1f;
    private float scroll = 0f, scrollTarget = 0f;
    private final float[] toggleAnim = new float[3];
    private boolean draggingScrollbar = false;
    private int draggingSlider = -1;
    private int hoverIdx = -1;
    private boolean cCam, cHalo, cFlash, dirty;
    private float cShake, cPart;
    private int cQual;
    private boolean cSky;
    private float skyAnim;
    private boolean cBoss, cAltBoss, cJojo;
    private float bossAnim, jojoAnim;
    /** Top of the tab content; the header shrinks to one line on short screens (phones). */
    private int top;
    private boolean compact;
    private final List<String> dims = new ArrayList<>();
    private int cDest;
    private float cfgScroll = 0f;
    private static final String[] QUAL = {"Low", "Medium", "High"};
    private final String countStr;

    /** The screen to go back to when this one closes (the Options screen it was opened from), or null. */
    private final Screen parent;

    public ModMenuScreen() { this(null); }

    public ModMenuScreen(Screen parent) {
        super(Component.literal("TheTrueOneAbove"));
        this.parent = parent;
        for (IModInfo info : ModList.get().getMods()) all.add(new Row(info));
        all.sort(Comparator.comparing(r -> r.name.toLowerCase(Locale.ROOT)));
        shown.addAll(all);
        countStr = all.size() + " mods loaded";
        cCam = TOAConfig.CINEMATIC_CAMERA.get();
        cHalo = TOAConfig.SHOW_HALO.get();
        cFlash = TOAConfig.FLASH_EFFECTS.get();
        cShake = TOAConfig.SHAKE.get().floatValue();
        cPart = TOAConfig.PARTICLES.get().floatValue();
        cQual = Mth.clamp(TOAConfig.QUALITY.get(), 0, 2);
        cSky = TOAConfig.RIFT_TO_JAYRSKY.get();
        skyAnim = cSky ? 1f : 0f;
        cBoss = TOAConfig.JAYRSKY_BOSS.get();
        cAltBoss = TOAConfig.ALT_BOSS.get();
        bossAnim = cBoss ? 1f : 0f;
        cJojo = TOAConfig.JOJO_SKIN.get();
        jojoAnim = cJojo ? 1f : 0f;
        dims.add("");
        var conn = Minecraft.getInstance().getConnection();
        if (conn != null) {
            List<String> found = new ArrayList<>();
            for (var key : conn.levels()) {
                String ns = key.location().getNamespace();
                if (ns.equals("the_wonderland") || (!ns.equals("minecraft") && key.location().getPath().contains("wonderland"))) {
                    found.add(key.location().toString());
                }
            }
            java.util.Collections.sort(found);
            dims.addAll(found);
        }
        String saved = TOAConfig.DESTINATION.get();
        if (!saved.isEmpty() && !dims.contains(saved)) dims.add(saved);
        cDest = Math.max(0, dims.indexOf(saved));
        toggleAnim[0] = cCam ? 1f : 0f;
        toggleAnim[1] = cHalo ? 1f : 0f;
        toggleAnim[2] = cFlash ? 1f : 0f;
    }

    // ------------------------------------------------------------------ setup

    @Override
    protected void init() {
        // ~86% of the screen, clamped to a comfortable reading size, never past a 20px margin
        pw = Math.min(width - 40, Mth.clamp((int) (width * 0.86f), 360, 640));
        ph = Math.min(height - 40, Mth.clamp((int) (height * 0.86f), 240, 400));
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        compact = ph < 300;
        top = py + (compact ? 36 : 70);
        listX = px + 14;
        listY = top + 30;
        listH = py + ph - 22 - listY;
        listW = (int) ((pw - 28) * 0.54f);
        detX = listX + listW + 10;
        detW = px + pw - 14 - detX;

        for (Row r : all) { r.cname = null; r.csub = null; }

        String keep = search != null ? search.getValue() : "";
        search = new EditBox(font, listX + 8, top + 7, listW - 24 - font.width(countStr), 12, Component.literal("Search"));
        search.setBordered(false);
        search.setHint(Component.literal("Search mods...").withStyle(ChatFormatting.DARK_GRAY));
        search.setTextColor(C_TEXT);
        search.setValue(keep);
        search.setResponder(s -> refilter());
        addRenderableWidget(search);

        select(selected);
    }

    private void refilter() {
        String q = search.getValue().trim().toLowerCase(Locale.ROOT);
        if (q.equals(lastSearch)) return;
        lastSearch = q;
        Row prev = selected >= 0 && selected < shown.size() ? shown.get(selected) : null;
        shown.clear();
        for (Row r : all) if (q.isEmpty() || r.key.contains(q)) shown.add(r);
        select(prev == null ? -1 : shown.indexOf(prev));
        scrollTarget = 0f;
    }

    private void select(int idx) {
        selected = idx;
        if (idx < 0 || idx >= shown.size()) { detail = null; return; }
        IModInfo info = shown.get(idx).info;
        int w = detW - 28;
        Detail d = new Detail();
        d.title = font.plainSubstrByWidth(info.getDisplayName(), w);
        d.idLine = font.plainSubstrByWidth("ID: " + info.getModId() + "   v" + info.getVersion(), w);
        try {
            d.fileLine = font.plainSubstrByWidth(info.getOwningFile().getFile().getFileName(), w);
        } catch (RuntimeException ignored) { }
        String desc = info.getDescription() == null ? "" : info.getDescription().trim();
        if (desc.isEmpty()) desc = "No description provided.";
        d.lines = font.split(Component.literal(desc), w);
        detail = d;
    }

    @Override
    public void onClose() { minecraft.setScreen(parent); }

    @Override
    // not a pause screen: pausing singleplayer saves every dimension (~50 with wonderland.jar), every time
    public boolean isPauseScreen() { return false; }

    // ------------------------------------------------------------------ helpers

    private static float approach(float cur, float target, float dt, float speed) {
        return cur + (target - cur) * (1f - (float) Math.exp(-speed * dt));
    }

    /** Alpha is floored at 5/255: vanilla text renders fully opaque below that. */
    private static int col(int rgb, float a) {
        int ia = Mth.clamp((int) (a * 255f), 5, 255);
        return (ia << 24) | (rgb & 0xFFFFFF);
    }

    /** Rounded rectangle with 1px corners: three fills. */
    private static void rr(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x + 1, y, x + w - 1, y + 1, c);
        g.fill(x, y + 1, x + w, y + h - 1, c);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, c);
    }

    private float contentHeight() { return shown.size() * ROW_H; }

    private float maxScroll() { return Math.max(0f, contentHeight() - listH); }

    // ------------------------------------------------------------------ render

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - lastNanos) / 1.0e9f);
        lastNanos = now;

        open = approach(open, 1f, dt, 11f);
        float e = Fx.easeOutCubic(Math.min(1f, open * 1.02f));
        scrollTarget = Mth.clamp(scrollTarget, 0f, maxScroll());
        scroll = approach(scroll, scrollTarget, dt, 16f);
        if (Math.abs(scroll - scrollTarget) < 0.05f) scroll = scrollTarget;
        float tabTarget = tabsX() + 2 + tab.ordinal() * TAB_W;
        skyAnim = approach(skyAnim, cSky ? 1f : 0f, dt, 16f);
        bossAnim = approach(bossAnim, cBoss ? 1f : 0f, dt, 16f);
        jojoAnim = approach(jojoAnim, cJojo ? 1f : 0f, dt, 16f);
        tabX = tabX < 0 ? tabTarget : approach(tabX, tabTarget, dt, 18f);

        hoverIdx = -1;
        if (tab == Tab.MODS && mouseX >= listX && mouseX < listX + listW - 8
                && mouseY >= listY && mouseY < listY + listH) {
            hoverIdx = (int) ((mouseY - listY + scroll) / ROW_H);
        }
        int offNow = Math.round(scroll);
        int hFirst = Math.max(0, offNow / ROW_H), hLast = Math.min(shown.size() - 1, (offNow + listH) / ROW_H);
        for (int i = hFirst; i <= hLast; i++) {
            Row r = shown.get(i);
            float target = i == hoverIdx ? 1f : 0f;
            if (r.hover != target) {
                r.hover = approach(r.hover, target, dt, 20f);
                if (Math.abs(r.hover - target) < 0.01f) r.hover = target;
            }
        }
        for (int i = 0; i < 3; i++) {
            boolean v = i == 0 ? cCam : i == 1 ? cHalo : cFlash;
            toggleAnim[i] = approach(toggleAnim[i], v ? 1f : 0f, dt, 16f);
        }

        final float ee = e;
        g.drawManaged(() -> {
            g.pose().pushPose();
            float sc = 0.965f + 0.035f * ee;
            g.pose().translate(width / 2f, height / 2f + (1f - ee) * 12f, 0f);
            g.pose().scale(sc, sc, 1f);
            g.pose().translate(-width / 2f, -height / 2f, 0f);

            // ---- pass 1: every rectangle ----
            g.fill(0, 0, width, height, col(0x050A16, 0.58f * ee));
            // drop shadow offset downwards, then a near-solid panel with a hairline edge
            for (int k = 1; k <= 3; k++) rr(g, px - k, py + 2 * k, pw + 2 * k, ph, col(0x000000, 0.10f * ee));
            rr(g, px, py, pw, ph, col(C_PANEL, 0.88f * ee));
            frame(g, px, py, pw, ph, col(0xFFFFFF, 0.12f * ee));
            g.fill(px + 14, top - 8, px + pw - 14, top - 7, col(0xFFFFFF, 0.08f * ee));
            // segmented tabs: one track, the active pill slides
            rr(g, tabsX(), tabsY(), 3 * TAB_W + 4, 20, col(0xFFFFFF, 0.06f * ee));
            rr(g, (int) tabX, tabsY() + 2, TAB_W, 16, col(C_ACCENT, ee));
            if (tab == Tab.MODS) modsFills(g, ee); else if (tab == Tab.CONFIG) configFills(g, mouseX, mouseY, ee); else skyFills(g, mouseX, mouseY, ee);

            // ---- pass 2: all text ----
            if (compact) {
                g.drawString(font, TITLE_BOLD, px + 18, tabsY() + 6, col(C_TEXT, ee), false);
            } else {
                g.drawString(font, TITLE_BOLD, px + 18, py + 12, col(C_TEXT, ee), false);
                g.drawString(font, "Installed mods and settings", px + 18, py + 24, col(C_SUB, ee), false);
            }
            tabLabel(g, "Mods", Tab.MODS, mouseX, mouseY, ee);
            tabLabel(g, "Settings", Tab.CONFIG, mouseX, mouseY, ee);
            tabLabel(g, "JayRSky", Tab.SKY, mouseX, mouseY, ee);
            if (tab == Tab.MODS) modsText(g, ee); else if (tab == Tab.CONFIG) configText(g, ee); else skyText(g, ee);
            String hint = "Alt or Esc to close";
            g.drawString(font, hint, px + pw - 18 - font.width(hint), py + ph - 15, col(C_SUB, 0.75f * ee), false);

            search.visible = tab == Tab.MODS;
            search.active = tab == Tab.MODS;
            super.render(g, mouseX, mouseY, partialTick);
            g.pose().popPose();
        });
    }

    /** One-pixel outline just outside the given rectangle (four fills, no overlap). */
    private static void frame(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x + 1, y, x + w - 1, y + 1, c);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, c);
        g.fill(x, y + 1, x + 1, y + h - 1, c);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, c);
    }

    private int tabsX() { return compact ? px + pw - 18 - (3 * TAB_W + 4) : px + 14; }
    private int tabsY() { return compact ? py + 8 : py + 40; }

    /** Which tab the point is over, or null. */
    private Tab tabAt(double mx, double my) {
        if (my < tabsY() || my >= tabsY() + 20) return null;
        int i = (int) Math.floor((mx - tabsX() - 2) / TAB_W);
        return i >= 0 && i < 3 ? Tab.values()[i] : null;
    }

    private void tabLabel(GuiGraphics g, String label, Tab t, int mx, int my, float e) {
        int x = tabsX() + 2 + t.ordinal() * TAB_W;
        int c = tab == t ? C_PANEL : (tabAt(mx, my) == t ? C_TEXT : C_SUB);
        g.drawString(font, label, x + (TAB_W - font.width(label)) / 2, tabsY() + 6, col(c, e), false);
    }

    // ---- mods tab

    private void modsFills(GuiGraphics g, float e) {
        rr(g, listX, top, listW, 22, col(0xFFFFFF, 0.08f * e));

        int y0 = listY, y1 = listY + listH, off = Math.round(scroll);
        g.enableScissor(listX, y0, listX + listW, y1);
        int first = Math.max(0, off / ROW_H), last = Math.min(shown.size() - 1, (off + listH) / ROW_H);
        for (int i = first; i <= last; i++) {
            Row r = shown.get(i);
            int ry = listY + i * ROW_H - off;
            boolean sel = i == selected;
            rr(g, listX, ry + 1, listW - 8, ROW_H - 3,
                    sel ? col(C_ACCENT, 0.18f * e) : col(0xFFFFFF, (0.04f + 0.08f * r.hover) * e));
            if (sel) frame(g, listX, ry + 1, listW - 8, ROW_H - 3, col(C_ACCENT, 0.6f * e));
        }
        g.disableScissor();

        if (maxScroll() > 0f) {
            int trackX = listX + listW - 5;
            int barH = Math.max(24, (int) (listH * (listH / contentHeight())));
            int barY = listY + (int) ((listH - barH) * (scroll / maxScroll()));
            g.fill(trackX, listY, trackX + 3, listY + listH, col(0xFFFFFF, 0.05f * e));
            g.fill(trackX, barY, trackX + 3, barY + barH, col(draggingScrollbar ? C_ACCENT : 0xB9C6E0, 0.7f * e));
        }
        rr(g, detX, top, detW, py + ph - 22 - top, col(0xFFFFFF, 0.05f * e));
        if (detail != null) {
            int ly = top + 14 + 14 + 14 + (detail.fileLine.isEmpty() ? 0 : 14) + 2;
            g.fill(detX + 14, ly, detX + detW - 14, ly + 1, col(0xFFFFFF, 0.14f * e));
        }
    }

    private void modsText(GuiGraphics g, float e) {
        int y0 = listY, y1 = listY + listH, off = Math.round(scroll);
        g.enableScissor(listX, y0, listX + listW, y1);
        int first = Math.max(0, off / ROW_H), last = Math.min(shown.size() - 1, (off + listH) / ROW_H);
        for (int i = first; i <= last; i++) {
            Row r = shown.get(i);
            int ry = listY + i * ROW_H - off;
            int tx = listX + 11 + Math.round(r.hover * 2f);
            if (r.cname == null) {
                r.cname = font.plainSubstrByWidth(r.name, listW - 40);
                r.csub = font.plainSubstrByWidth(r.sub, listW - 40);
            }
            g.drawString(font, r.cname, tx, ry + 5, col(C_TEXT, e), false);
            g.drawString(font, r.csub, tx, ry + 16, col(C_SUB, e), false);
        }
        g.disableScissor();
        if (shown.isEmpty()) g.drawString(font, "No mods match.", listX + 12, listY + 10, col(C_SUB, e), false);
        g.drawString(font, countStr, listX + listW - 8 - font.width(countStr), top + 7, col(C_SUB, e), false);

        if (detail == null) {
            g.drawString(font, "Select a mod to see details.", detX + 14, top + 16, col(C_SUB, e), false);
            return;
        }
        int x = detX + 14, y = top + 14;
        g.drawString(font, detail.title, x, y, col(C_TEXT, e), false);
        y += 14;
        g.drawString(font, detail.idLine, x, y, col(C_SUB, e), false);
        y += 14;
        if (!detail.fileLine.isEmpty()) {
            g.drawString(font, detail.fileLine, x, y, col(C_SUB, e), false);
            y += 14;
        }
        y += 8;
        int maxY = py + ph - 30;
        for (FormattedCharSequence line : detail.lines) {
            if (y + 9 > maxY) break;
            g.drawString(font, line, x, y, col(0xDCE4F5, e), false);
            y += 11;
        }
    }

    // ---- JayRSky tab

    private int skyHeroY() { return top; }
    private int skyToggleY() { return top + 58; }
    private int skyItemsY() { return skyToggleY() + CFG_H + 4; }

    private void sendDestination() {
        if (TrueOneAboveMod.isChosen(Minecraft.getInstance().player)) {
            TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.SetDestination(ClientHooks.effectiveDestination()));
        }
    }

    private void skyFills(GuiGraphics g, int mx, int my, float e) {
        int x = cfgX(), w = cfgW();
        int ty = skyToggleY();
        boolean hov = mx >= x && mx < x + w && my >= ty && my < ty + CFG_H;
        rr(g, x, ty, w, CFG_H, col(0xFFFFFF, (hov ? 0.12f : 0.06f) * e));
        toggle(g, x + w - 14 - 34, ty + (CFG_H - 16) / 2, skyAnim, hov, e);

        int iy = skyItemsY();
        if (iy + CFG_H <= py + ph - 22) {
            rr(g, x, iy, w, CFG_H, col(0xFFFFFF, 0.06f * e));
        }
    }

    private void skyText(GuiGraphics g, float e) {
        int x = cfgX(), y = skyHeroY();
        g.pose().pushPose();
        g.pose().translate(x + 2, y + 4, 0f);
        g.pose().scale(2f, 2f, 1f);
        g.drawString(font, "JayRSky", 0, 0, col(C_TEXT, e), false);
        g.pose().popPose();
        String dest = ClientHooks.effectiveDestination();
        String now = dest.isEmpty() ? "Auto" : dest.substring(dest.indexOf(':') + 1);
        g.drawString(font, font.plainSubstrByWidth("A sky realm built around Atlas Client. Rifts lead to: " + now, cfgW() - 4),
                x + 2, y + 28, col(C_SUB, e), false);

        int ty = skyToggleY();
        g.drawString(font, "Rift leads to JayRSky", x + 14, ty + 8, col(C_TEXT, e), false);
        g.drawString(font, font.plainSubstrByWidth("Your reality break opens straight into JayRSky.", cfgW() - 80),
                x + 14, ty + 21, col(C_SUB, e), false);

        int iy = skyItemsY();
        if (iy + CFG_H <= py + ph - 22) {
            g.drawString(font, "Flarial & Atlas", x + 14, iy + 8, col(C_TEXT, e), false);
            g.drawString(font, font.plainSubstrByWidth("Use one for the Power of JayRSky: a lesser TheTrueOneAbove, 1 minute.", cfgW() - 70),
                    x + 14, iy + 21, col(C_SUB, e), false);
        }
    }

    // ---- config tab

    private static final String[] NAMES = {"Cinematic camera", "Golden halo", "Flashing effects"};
    private static final String[] DESCS = {"Front-facing camera during Let there be light.",
            "Show the halo while ascending.",
            "Impact frames and screen flashes. Turn off if flashing bothers you."};

    private int cfgX() { return px + 18; }
    private int cfgW() { return pw - 36; }
    // Rows keep their ids (0..8) for the click code; SLOT orders them on screen into two sections:
    // Visuals = quality, particles, shake, camera, halo, flash; JayRSky = rift destination, boss, Alt.
    private static final int CFG_ROWS = 12;
    private static final int[] SLOT = {3, 4, 5, 2, 1, 0, 6, 7, 11, 8, 10, 9};
    private static final int SECTION2 = 6;
    /** Offset of a slot from the top of the list: a heading above each section, a wider gap before the second. */
    private static int slotOff(int s) { return 20 + s * (CFG_H + 4) + (s >= SECTION2 ? 28 : 0); }
    private int cfgBase() { return top + 2; }
    private int cfgY(int i) { return cfgBase() + slotOff(SLOT[i]) - Math.round(cfgScroll); }
    private int cfgTop() { return top - 4; }
    private int cfgBottom() { return py + ph - 22; }
    private float maxCfgScroll() { return Math.max(0f, slotOff(CFG_ROWS - 1) + CFG_H + 4 - (cfgBottom() - cfgBase())); }
    private boolean flarialOn() {
        return minecraft != null && minecraft.player != null && ClientEvents.flarialOf(minecraft.player) != null;
    }

    /** Left edge of the Flarial row's chip c: 0 = "Become him" / "Leave form" (84 wide), 1 = "Stand" (64 wide). */
    private int flarialChip(int c) { return cfgX() + cfgW() - 14 - 84 - (c == 0 ? 0 : 70); }

    private boolean rowEnabled(int i) {
        return i == 11 ? net.minecraftforge.fml.ModList.get().isLoaded("god") : (i != 7 && i != 9 && i != 10) || ClientEvents.illusionerLoaded();
    }
    private int sliderX() { return cfgX() + cfgW() - 14 - 150; }

    private static int lerpColor(int a, int b, float t) {
        int r = (int) Mth.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
        int gg = (int) Mth.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
        int bl = (int) Mth.lerp(t, a & 255, b & 255);
        return (r << 16) | (gg << 8) | bl;
    }

    /** On/off switch; the track lightens under the pointer. */
    private static void toggle(GuiGraphics g, int tx, int ty, float t, boolean hov, float e) {
        rr(g, tx, ty, 34, 16, col(lerpColor(hov ? 0x7F8CA8 : 0x5E6B88, C_ACCENT, t), e));
        rr(g, tx + 2 + Math.round(t * 18f), ty + 2, 12, 12, col(0xFFFFFF, e));
    }

    private void configFills(GuiGraphics g, int mx, int my, float e) {
        g.enableScissor(px, cfgTop(), px + pw, cfgBottom());
        for (int i = 0; i < CFG_ROWS; i++) {
            int y = cfgY(i);
            if (y + CFG_H < cfgTop() || y > cfgBottom()) continue;
            float re = rowEnabled(i) ? e : 0.4f * e;
            boolean hov = rowEnabled(i) && my >= cfgTop() && my < cfgBottom() && mx >= cfgX() && mx < cfgX() + cfgW() && my >= y && my < y + CFG_H;
            rr(g, cfgX(), y, cfgW(), CFG_H, col(0xFFFFFF, ((hov || draggingSlider == i) ? 0.12f : 0.06f) * re));
            if (i < 3 || i == 7 || i == 10) {
                toggle(g, cfgX() + cfgW() - 14 - 34, y + (CFG_H - 16) / 2, i == 7 ? bossAnim : i == 10 ? jojoAnim : toggleAnim[i], hov, re);
            } else if (i == 9 && !flarialOn()) { // two choices: wear him, or call him as your Stand
                int by = y + (CFG_H - 18) / 2;
                for (int c = 0; c < 2; c++) {
                    int bx = flarialChip(c), bw = c == 0 ? 84 : 64;
                    boolean ch = hov && mx >= bx && mx < bx + bw;
                    rr(g, bx, by, bw, 18, col(C_ACCENT, (ch ? 0.26f : 0.12f) * re));
                    frame(g, bx, by, bw, 18, col(C_ACCENT, 0.7f * re));
                }
            } else if (i >= 5) {
                // outlined chip: the value reads at full contrast, the fill only hints state
                int bw = i == 6 ? 150 : 84;
                int bx = cfgX() + cfgW() - 14 - bw, by = y + (CFG_H - 18) / 2;
                rr(g, bx, by, bw, 18, col(C_ACCENT, (hov ? 0.22f : 0.12f) * re));
                frame(g, bx, by, bw, 18, col(C_ACCENT, 0.7f * re));
            } else {
                float v = i == 3 ? cShake : cPart;
                int sx = sliderX(), sy = y + CFG_H / 2 - 2;
                g.fill(sx, sy, sx + 150, sy + 4, col(0xFFFFFF, 0.22f * e));
                g.fill(sx, sy, sx + Math.max(4, (int) (150 * v)), sy + 4, col(C_ACCENT, e));
                rr(g, sx + (int) (150 * v) - 5, sy - 4, 10, 12, col(0xFFFFFF, e));
            }
        }
        float ms = maxCfgScroll();
        if (ms > 0f) {
            int th = cfgBottom() - cfgBase();
            int barH = Math.max(24, (int) (th * (th / (th + ms))));
            int barY = cfgBase() + (int) ((th - barH) * (cfgScroll / ms));
            g.fill(px + pw - 12, barY, px + pw - 9, barY + barH, col(0xFFFFFF, 0.25f * e));
        }
        g.disableScissor();
    }

    private void configText(GuiGraphics g, float e) {
        g.enableScissor(px, cfgTop(), px + pw, cfgBottom());
        sectionHeading(g, "Visuals", cfgBase() + slotOff(0) - 14 - Math.round(cfgScroll), e);
        sectionHeading(g, "JayRSky", cfgBase() + slotOff(SECTION2) - 14 - Math.round(cfgScroll), e);
        for (int i = 0; i < CFG_ROWS; i++) {
            int y = cfgY(i);
            if (y + CFG_H < cfgTop() || y > cfgBottom()) continue;
            if (i == 7) {
                boolean ill = ClientEvents.illusionerLoaded();
                float re = ill ? e : 0.4f * e;
                String sub = ill ? "Point at a player and " + (cAltBoss ? "hold Alt" : "press " + ClientEvents.JAYRSKY_KEY.getTranslatedKeyMessage().getString())
                        + ": Flarial opens his rift on them." : "Needs The Illusioner mod in your mods folder.";
                g.drawString(font, "Flarial boss", cfgX() + 14, y + 8, col(C_TEXT, re), false);
                g.drawString(font, font.plainSubstrByWidth(sub, cfgW() - 80), cfgX() + 14, y + 21, col(C_SUB, re), false);
                continue;
            }
            if (i == 11) {
                boolean on = minecraft.player != null && GodBody.active(minecraft.player);
                float re = rowEnabled(11) ? e : 0.4f * e;
                String sub = !rowEnabled(11) ? "Needs The God Legacy mod in your mods folder."
                        : "His body and his acts. Tap " + ClientEvents.JAYRSKY_KEY.getTranslatedKeyMessage().getString() + " for the acts of God.";
                g.drawString(font, "Become God", cfgX() + 14, y + 8, col(C_TEXT, re), false);
                g.drawString(font, font.plainSubstrByWidth(sub, cfgW() - 120), cfgX() + 14, y + 21, col(C_SUB, re), false);
                String an = on ? "Leave form" : "Become God";
                int bx = cfgX() + cfgW() - 14 - 84, by = y + (CFG_H - 18) / 2;
                g.drawString(font, an, bx + (84 - font.width(an)) / 2, by + 5, col(0xFFFFFF, re), false);
                continue;
            }
            if (i == 10) {
                float re = ClientEvents.illusionerLoaded() ? e : 0.4f * e;
                g.drawString(font, "JoJo bean skin", cfgX() + 14, y + 8, col(C_TEXT, re), false);
                g.drawString(font, font.plainSubstrByWidth("The boss looks like JoJo bean instead of Flarial.", cfgW() - 80), cfgX() + 14, y + 21, col(C_SUB, re), false);
                continue;
            }
            if (i == 9) {
                boolean ill = ClientEvents.illusionerLoaded();
                float re = ill ? e : 0.4f * e;
                boolean on = flarialOn();
                String key = cAltBoss ? "Alt" : ClientEvents.JAYRSKY_KEY.getTranslatedKeyMessage().getString();
                String sub = !ill ? "Needs The Illusioner mod in your mods folder."
                        : "Tap " + key + " for the attack wheel, then tap an attack.";
                g.drawString(font, "Become Flarial", cfgX() + 14, y + 8, col(C_TEXT, re), false);
                g.drawString(font, font.plainSubstrByWidth(sub, cfgW() - (on ? 120 : 190)), cfgX() + 14, y + 21, col(C_SUB, re), false);
                int by = y + (CFG_H - 18) / 2;
                for (int c = 0; c < (on ? 1 : 2); c++) {
                    String an = on ? "Leave form" : c == 0 ? "Become him" : "Stand";
                    int bx = flarialChip(c), bw = c == 0 ? 84 : 64;
                    g.drawString(font, an, bx + (bw - font.width(an)) / 2, by + 5, col(0xFFFFFF, re), false);
                }
                continue;
            }
            if (i == 8) {
                g.drawString(font, "Alt ability", cfgX() + 14, y + 8, col(C_TEXT, e), false);
                String sub = cAltBoss && !ClientEvents.illusionerLoaded() ? "The boss needs The Illusioner mod in your mods folder."
                        : cAltBoss && !cBoss ? "Turn on Flarial boss above for Alt to start it." : "What holding Alt does.";
                g.drawString(font, font.plainSubstrByWidth(sub, cfgW() - 120), cfgX() + 14, y + 21, col(C_SUB, e), false);
                String an = cAltBoss ? "Flarial boss" : "Gate";
                int bx = cfgX() + cfgW() - 14 - 84, by = y + (CFG_H - 18) / 2;
                g.drawString(font, an, bx + (84 - font.width(an)) / 2, by + 5, col(0xFFFFFF, e), false);
                continue;
            }
            if (i == 6) {
                g.drawString(font, "Rift destination", cfgX() + 14, y + 8, col(C_TEXT, e), false);
                g.drawString(font, dims.size() > 1 ? "Click to cycle the Wonderland dimension." : "No Wonderland dimensions found.",
                        cfgX() + 14, y + 21, col(C_SUB, e), false);
                String dn = cDest == 0 ? "Auto (random)" : dims.get(cDest);
                if (cDest != 0) dn = dn.substring(dn.indexOf(':') + 1);
                if (cSky) dn = "JayRSky (tab)";
                dn = font.plainSubstrByWidth(dn, 140);
                int bx = cfgX() + cfgW() - 14 - 150, by = y + (CFG_H - 18) / 2;
                g.drawString(font, dn, bx + (150 - font.width(dn)) / 2, by + 5, col(0xFFFFFF, e), false);
                continue;
            }
            if (i == 5) {
                g.drawString(font, "Graphics quality", cfgX() + 14, y + 8, col(C_TEXT, e), false);
                g.drawString(font, "Tuned for phones (Low/Medium) and desktop GPUs (High).", cfgX() + 14, y + 21, col(C_SUB, e), false);
                String qn = QUAL[cQual];
                int bx = cfgX() + cfgW() - 14 - 84, by = y + (CFG_H - 18) / 2;
                g.drawString(font, qn, bx + (84 - font.width(qn)) / 2, by + 5, col(0xFFFFFF, e), false);
                continue;
            }
            if (i < 3) {
                g.drawString(font, NAMES[i], cfgX() + 14, y + 8, col(C_TEXT, e), false);
                g.drawString(font, DESCS[i], cfgX() + 14, y + 21, col(C_SUB, e), false);
            } else {
                float v = i == 3 ? cShake : cPart;
                g.drawString(font, i == 3 ? "Screen shake" : "Particle density", cfgX() + 14, y + 8, col(C_TEXT, e), false);
                g.drawString(font, Math.round(v * 100f) + "%", cfgX() + 14, y + 21, col(C_SUB, e), false);
            }
        }
        g.disableScissor();
    }

    private void sectionHeading(GuiGraphics g, String label, int y, float e) {
        if (y + 9 < cfgTop() || y > cfgBottom()) return;
        Component c = Component.literal(label).withStyle(ChatFormatting.BOLD);
        int w = font.width(c);
        g.drawString(font, c, cfgX() + 2, y, col(C_TEXT, e), false);
        g.fill(cfgX() + w + 10, y + 4, cfgX() + cfgW(), y + 5, col(0xFFFFFF, 0.10f * e));
    }

    private void setSlider(int idx, double mx) {
        double v = Mth.clamp((mx - sliderX()) / 150.0, 0.0, 1.0);
        v = Math.round(v * 100.0) / 100.0;
        if (idx == 3) { cShake = (float) v; save(TOAConfig.SHAKE, v); }
        else { cPart = (float) v; save(TOAConfig.PARTICLES, v); }
    }

    /** Updates the in-memory value only; the file is written once by flush(). */
    private <T> void save(ForgeConfigSpec.ConfigValue<T> cv, T value) {
        try {
            cv.set(value);
            dirty = true;
        } catch (RuntimeException ignored) { }
    }

    private void flush() {
        if (!dirty) return;
        dirty = false;
        try {
            TOAConfig.QUALITY.save();
        } catch (RuntimeException ignored) { }
    }

    @Override
    public void removed() {
        flush();
        super.removed();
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
            Tab hit = tabAt(mx, my);
            if (hit != null) {
                if (hit == Tab.CONFIG && tab != Tab.CONFIG) cfgScroll = 0f;
                tab = hit;
                return true;
            }
            if (tab == Tab.SKY) {
                int y = skyToggleY();
                if (mx >= cfgX() && mx < cfgX() + cfgW() && my >= y && my < y + CFG_H) {
                    cSky = !cSky;
                    save(TOAConfig.RIFT_TO_JAYRSKY, cSky);
                    flush();
                    sendDestination();
                    return true;
                }
                return super.mouseClicked(mx, my, button);
            }
            if (tab == Tab.MODS) {
                if (maxScroll() > 0f && mx >= listX + listW - 9 && mx < listX + listW && my >= listY && my < listY + listH) {
                    draggingScrollbar = true;
                    dragScrollbarTo(my);
                    return true;
                }
                if (mx >= listX && mx < listX + listW - 8 && my >= listY && my < listY + listH) {
                    int idx = (int) ((my - listY + scroll) / ROW_H);
                    if (idx >= 0 && idx < shown.size()) select(idx);
                    return true;
                }
            } else {
                for (int i = 0; i < CFG_ROWS; i++) {
                    int y = cfgY(i);
                    if (my < cfgTop() || my >= cfgBottom()) break;
                    if (mx >= cfgX() && mx < cfgX() + cfgW() && my >= y && my < y + CFG_H) {
                        if (!rowEnabled(i)) return true;
                        if (i == 7) { cBoss = !cBoss; save(TOAConfig.JAYRSKY_BOSS, cBoss); flush(); }
                        else if (i == 10) {
                            cJojo = !cJojo; save(TOAConfig.JOJO_SKIN, cJojo); flush();
                            minecraft.getResourcePackRepository().reload(); // re-runs our finder, which adds the pack only while on
                            minecraft.reloadResourcePacks();
                        }
                        else if (i == 11) TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.GodForm());
                        else if (i == 8) { cAltBoss = !cAltBoss; save(TOAConfig.ALT_BOSS, cAltBoss); flush(); }
                        else if (i == 9) {
                            boolean on = flarialOn(), him = on || mx >= flarialChip(0);
                            if (!him && (mx < flarialChip(1) || mx >= flarialChip(1) + 64)) return true; // not on a chip
                            ClientEvents.standFor = !on && !him ? minecraft.player.getUUID() : null;
                            TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.FlarialForm(!on && !him));
                        }
                        else if (i == 0) { cCam = !cCam; save(TOAConfig.CINEMATIC_CAMERA, cCam); flush(); }
                        else if (i == 1) { cHalo = !cHalo; save(TOAConfig.SHOW_HALO, cHalo); flush(); }
                        else if (i == 2) { cFlash = !cFlash; save(TOAConfig.FLASH_EFFECTS, cFlash); flush(); }
                        else if (i == 6) {
                            if (dims.size() > 1) {
                                cDest = (cDest + 1) % dims.size();
                                String v = dims.get(cDest);
                                save(TOAConfig.DESTINATION, v);
                                flush();
                                sendDestination();
                            }
                        }
                        else if (i == 5) { cQual = (cQual + 1) % 3; save(TOAConfig.QUALITY, cQual); flush(); }
                        else if (mx >= sliderX() - 8) { draggingSlider = i; setSlider(i, mx); }
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private void dragScrollbarTo(double my) {
        int barH = Math.max(24, (int) (listH * (listH / contentHeight())));
        float t = (float) ((my - listY - barH / 2.0) / (listH - barH));
        scrollTarget = Mth.clamp(t, 0f, 1f) * maxScroll();
        scroll = scrollTarget;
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
        flush();
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (tab == Tab.SKY) return true;
        if (tab == Tab.MODS) {
            scrollTarget = Mth.clamp(scrollTarget - (float) delta * ROW_H * 1.6f, 0f, maxScroll());
            return true;
        }
        cfgScroll = Mth.clamp(cfgScroll - (float) delta * 24f, 0f, maxCfgScroll());
        return true;
    }
}
