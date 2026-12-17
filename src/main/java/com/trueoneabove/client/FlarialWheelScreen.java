package com.trueoneabove.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.trueoneabove.Packets;
import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.Set;

/**
 * Flarial's attack wheel, touch first: tap the key to open, tap a wedge to cast, tap the middle (or outside) to close.
 * Keyboard: hold the key, point, release on a wedge. The HARD pill picks the hard version where one exists.
 */
public class FlarialWheelScreen extends Screen {
    /** id, full name, wedge label, family (index into FAMILY). Families sit together around the ring. */
    private static final String[][] SLICES = {
            {"domain", "Open Domain", "Domain", "0"},
            {"prism_bolts", "Prism Bolts", "Bolts", "1"}, {"prism_dash", "Prism Dash", "Dash", "1"},
            {"prism_grid", "Prism Grid", "Grid", "1"}, {"everlasting_rainbow", "Everlasting Rainbow", "Rainbow", "1"},
            {"sun_dance", "Sun Dance", "Dance", "2"}, {"sun_lines", "Sun Lines", "Lines", "2"}, {"meteor_swarm", "Meteor Swarm", "Meteors", "2"},
            {"ethereal_lance_sweep", "Lance Sweep", "Sweep", "3"}, {"ethereal_lance_crown", "Lance Crown", "Crown", "3"},
            {"phantom_tornado", "Phantom Tornado", "Tornado", "4"}, {"ghosted_ravager", "Ghosted Ravager", "Ravager", "4"},
            {"ghosted_illagers", "Ghosted Illagers", "Illagers", "4"}, {"ghosted_phantom", "Ghosted Phantom", "Phantom", "4"},
            {"masquerade", "Masquerade", "Masque", "4"},
            {"prism_ascension", "Prism Ascension", "Ascend", "5"}, {"illusioner_clones", "Illusioner Clones", "Clones", "5"},
            {"shattered_path", "Shattered Path", "Path", "5"}};
    private static final String[] FAMILY = {"His realm", "Prism", "Sun", "Lance", "Ghosts", "Arena"};
    private static final int[] TINT = {0xFFC857, 0x5FD4FF, 0xFF8A3D, 0xFF4D6D, 0xA77BFF, 0x7F9CC8};
    /** Same list as the server's (it checks again): these have a "_hard" version. */
    private static final Set<String> HAS_HARD = Set.of("meteor_swarm", "ghosted_ravager", "phantom_tornado", "ghosted_illagers",
            "ghosted_phantom", "prism_bolts", "everlasting_rainbow", "sun_dance", "sun_lines", "prism_dash", "prism_grid");
    private static final int C_PANEL = 0x0B1426, C_ACCENT = 0x8FD0FF, C_TEXT = 0xF8FAFF, C_SUB = 0xB8C6E2, C_HARD = 0xFF4D6D;
    private static final int N = SLICES.length;
    private static final double STEP = Math.PI * 2 / N, GAP = Math.toRadians(1.5D);

    private static boolean hard; // remembered between openings

    /** Inside his domain the same wedge closes it (the server toggles). */
    private static boolean inDomain() {
        var p = net.minecraft.client.Minecraft.getInstance().player;
        return p != null && p.level().dimension().location().toString().equals("illusioner:corrupted_void");
    }

    private final KeyMapping key;
    private final long opened = Util.getMillis();
    private int hover = -1;
    private boolean released, moved, done;
    private double startX = Double.NaN, startY;

    public FlarialWheelScreen(KeyMapping key) {
        super(Component.literal("Flarial"));
        this.key = key;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private float outer() { return Math.min(width, height) * 0.42F; }

    private float inner() { return outer() * 0.36F; }

    private float ease() {
        float t = Math.min(1.0F, (Util.getMillis() - opened) / 150.0F);
        return 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
    }

    private void pick(double mx, double my) {
        if (Double.isNaN(startX)) { startX = mx; startY = my; }
        else if (Math.abs(mx - startX) + Math.abs(my - startY) > 8) moved = true;
        double dx = mx - width / 2.0D, dy = my - height / 2.0D, d = Math.sqrt(dx * dx + dy * dy);
        if (d < inner() || d > outer() + 16) { hover = -1; return; } // middle or outside: nothing
        double a = Math.atan2(dx, -dy); // 0 at the top, clockwise
        if (a < 0) a += Math.PI * 2;
        hover = (int) Math.round(a / STEP) % N;
    }

    private boolean onPill(double mx, double my) {
        return Math.abs(mx - width / 2.0D) <= 22 && my >= height / 2.0D + 6 && my <= height / 2.0D + 18;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        pick(mx, my);
        float e = ease();
        g.fill(0, 0, width, height, (int) (0x90 * e) << 24 | 0x050A16);
        g.pose().pushPose();
        g.pose().translate(width / 2.0F, height / 2.0F, 0);
        float s = 0.85F + 0.15F * e;
        g.pose().scale(s, s, 1);
        Matrix4f m = g.pose().last().pose();
        float r1 = outer(), r0 = inner();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < N; i++) {
            int tint = TINT[Integer.parseInt(SLICES[i][3])];
            boolean on = i == hover;
            double mid = i * STEP, a0 = mid - STEP / 2 + GAP, a1 = mid + STEP / 2 - GAP;
            float push = on ? 6 : 0, ox = (float) Math.sin(mid) * push, oy = (float) -Math.cos(mid) * push;
            // dark glass shaded toward the family colour, brighter when chosen; rim on the outside edge
            arc(b, m, ox, oy, r0, r1, a0, a1, mix(C_PANEL, tint, on ? 0.55F : 0.22F), (on ? 0.95F : 0.78F) * e);
            arc(b, m, ox, oy, r1 - (on ? 4 : 2), r1, a0, a1, on ? C_ACCENT : tint, (on ? 1.0F : 0.8F) * e);
        }
        arc(b, m, 0, 0, 0, r0 - 4, 0, Math.PI * 2, C_PANEL, 0.92F * e); // middle disc
        arc(b, m, 0, 0, r0 - 5, r0 - 4, 0, Math.PI * 2, C_ACCENT, 0.6F * e);
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableCull();

        // labels run outward along each wedge, flipped on the left so they never read upside down
        float rl = (r0 + r1) / 2;
        for (int i = 0; i < N; i++) {
            double mid = i * STEP;
            float rr = rl + (i == hover ? 6 : 0);
            g.pose().pushPose();
            g.pose().translate((float) Math.sin(mid) * rr, (float) -Math.cos(mid) * rr, 0);
            g.pose().mulPose(Axis.ZP.rotationDegrees((float) Math.toDegrees(mid) - 90 + (mid > Math.PI ? 180 : 0)));
            String l = i == 0 && inDomain() ? "Close" : SLICES[i][2];
            float ls = Math.min(0.75F, (r1 - r0 - 10) / Math.max(1, font.width(l)));
            g.pose().scale(ls, ls, 1);
            g.drawString(font, l, -font.width(l) / 2, -4, col(i == hover ? 0xFFFFFF : C_TEXT, e), false);
            g.pose().popPose();
        }

        // middle: what you point at, its family, and the HARD pill
        String name = hover < 0 ? "Flarial" : hover == 0 && inDomain() ? "Close Domain" : SLICES[hover][1];
        String sub = hover < 0 ? "Tap an attack" : hard && !HAS_HARD.contains(SLICES[hover][0]) ? "No hard version"
                : FAMILY[Integer.parseInt(SLICES[hover][3])];
        centred(g, name, -18, (r0 - 8) * 2, col(hover < 0 ? C_ACCENT : C_TEXT, e));
        centred(g, sub, -7, (r0 - 8) * 2, col(C_SUB, e));
        int pill = hard ? C_HARD : C_SUB;
        g.fill(-22, 6, 22, 18, col(pill, (hard ? 0.45F : 0.12F) * e));
        g.renderOutline(-22, 6, 44, 12, col(pill, 0.9F * e));
        g.drawString(font, "HARD", -font.width("HARD") / 2, 8, col(hard ? 0xFFFFFF : C_SUB, e), false);
        g.pose().popPose();
    }

    private void centred(GuiGraphics g, String text, int y, float maxW, int color) {
        float sc = Math.min(1.0F, maxW / Math.max(1, font.width(text)));
        g.pose().pushPose();
        g.pose().scale(sc, sc, 1);
        g.drawString(font, text, -font.width(text) / 2, Math.round(y / sc), color, false);
        g.pose().popPose();
    }

    /** A ring segment from angle a0 to a1 (clockwise from the top), radii r0..r1, as triangles. */
    private static void arc(BufferBuilder b, Matrix4f m, float ox, float oy, float r0, float r1, double a0, double a1, int rgb, float alpha) {
        int steps = Math.max(2, (int) Math.ceil((a1 - a0) / Math.toRadians(4)));
        int r = rgb >> 16 & 255, gr = rgb >> 8 & 255, bl = rgb & 255, al = Math.round(Math.max(0, Math.min(1, alpha)) * 255);
        for (int k = 0; k < steps; k++) {
            double p = a0 + (a1 - a0) * k / steps, q = a0 + (a1 - a0) * (k + 1) / steps;
            float sp = (float) Math.sin(p), cp = (float) -Math.cos(p), sq = (float) Math.sin(q), cq = (float) -Math.cos(q);
            float[][] v = {{sp * r0, cp * r0}, {sp * r1, cp * r1}, {sq * r1, cq * r1}, {sq * r0, cq * r0}};
            for (int t : new int[]{0, 1, 2, 0, 2, 3})
                b.vertex(m, ox + v[t][0], oy + v[t][1], 0).color(r, gr, bl, al).endVertex();
        }
    }

    private static int mix(int a, int c, float t) {
        int r = (int) ((a >> 16 & 255) + ((c >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = (int) ((a >> 8 & 255) + ((c >> 8 & 255) - (a >> 8 & 255)) * t);
        int b = (int) ((a & 255) + ((c & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | b;
    }

    private static int col(int rgb, float alpha) { return Math.round(Math.max(0, Math.min(1, alpha)) * 255) << 24 | rgb; }

    /** Keyboard: releasing the key on a wedge you aimed at casts it. A quick tap (no aim) leaves the wheel open for touch. */
    @Override
    public void tick() {
        if (!released && !held()) {
            released = true;
            if (hover >= 0 && moved) cast(hover);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (onPill(mx, my)) { hard = !hard; return true; }
        pick(mx, my);
        if (hover >= 0) cast(hover);
        else onClose(); // middle or outside: close
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (released && key.matches(keyCode, scanCode)) { onClose(); return true; } // the key again closes it
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private boolean held() {
        if (minecraft == null) return false;
        InputConstants.Key k = key.getKey();
        long w = minecraft.getWindow().getWindow();
        if (k.getType() == InputConstants.Type.MOUSE) return GLFW.glfwGetMouseButton(w, k.getValue()) == GLFW.GLFW_PRESS;
        return k.getValue() != InputConstants.UNKNOWN.getValue() && InputConstants.isKeyDown(w, k.getValue());
    }

    private void cast(int i) {
        if (done) return;
        done = true;
        TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.FlarialCast(SLICES[i][0], hard && HAS_HARD.contains(SLICES[i][0])));
        onClose();
    }
}
