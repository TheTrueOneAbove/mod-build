package com.trueoneabove.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.trueoneabove.Packets;
import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Hold the Flarial key: his attacks sit in a ring; release (or click) on one to cast it. Sneak for the hard version. */
public class FlarialWheelScreen extends Screen {
    private static final String[][] SLICES = {
            {"domain", "Domain"}, {"prism_bolts", "Prism Bolts"}, {"meteor_swarm", "Meteor Swarm"},
            {"sun_dance", "Sun Dance"}, {"sun_lines", "Sun Lines"}, {"everlasting_rainbow", "Everlasting Rainbow"},
            {"prism_dash", "Prism Dash"}, {"prism_grid", "Prism Grid"}, {"phantom_tornado", "Phantom Tornado"},
            {"ghosted_ravager", "Ghosted Ravager"}, {"ghosted_illagers", "Ghosted Illagers"}, {"ghosted_phantom", "Ghosted Phantom"},
            {"ethereal_lance_sweep", "Lance Sweep"}, {"ethereal_lance_crown", "Lance Crown"}, {"masquerade", "Masquerade"},
            {"prism_ascension", "Prism Ascension"}, {"illusioner_clones", "Clones"}, {"shattered_path", "Shattered Path"}};
    private static final int C_ACCENT = 0x8FD0FF, C_TEXT = 0xF8FAFF, C_SUB = 0xB8C6E2;

    private final KeyMapping key;
    private int hover = -1;
    private boolean sent;

    public FlarialWheelScreen(KeyMapping key) {
        super(Component.literal("Flarial"));
        this.key = key;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private int radius() { return Math.min(width, height) / 2 - 24; }

    private void pick(double mx, double my) {
        double dx = mx - width / 2.0D, dy = my - height / 2.0D;
        if (dx * dx + dy * dy < 30 * 30) { hover = -1; return; } // centre: cancel
        double a = Math.atan2(dx, -dy); // 0 at the top, clockwise
        if (a < 0) a += Math.PI * 2;
        hover = (int) Math.round(a / (Math.PI * 2 / SLICES.length)) % SLICES.length;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        pick(mx, my);
        g.fill(0, 0, width, height, 0x80050A16);
        int cx = width / 2, cy = height / 2, r = radius();
        for (int i = 0; i < SLICES.length; i++) {
            double a = i * Math.PI * 2 / SLICES.length;
            int x = cx + (int) (Math.sin(a) * r), y = cy - (int) (Math.cos(a) * r);
            String label = SLICES[i][1];
            int w = font.width(label) + 12;
            boolean on = i == hover;
            g.fill(x - w / 2, y - 9, x + w / 2, y + 9, on ? 0xE02A4A78 : 0xC00B1426);
            if (on) g.renderOutline(x - w / 2, y - 9, w, 18, 0xFF000000 | C_ACCENT);
            g.drawCenteredString(font, label, x, y - 4, on ? C_ACCENT : C_TEXT);
        }
        String mid = hover < 0 ? "Cancel" : SLICES[hover][1];
        g.drawCenteredString(font, mid, cx, cy - 10, C_TEXT);
        g.drawCenteredString(font, "Release to cast · Sneak: hard", cx, cy + 4, C_SUB);
    }

    @Override
    public void tick() {
        if (!held()) cast();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        pick(mx, my);
        cast();
        return true;
    }

    private boolean held() {
        if (minecraft == null) return false;
        InputConstants.Key k = key.getKey();
        long w = minecraft.getWindow().getWindow();
        if (k.getType() == InputConstants.Type.MOUSE) return GLFW.glfwGetMouseButton(w, k.getValue()) == GLFW.GLFW_PRESS;
        return k.getValue() != InputConstants.UNKNOWN.getValue() && InputConstants.isKeyDown(w, k.getValue());
    }

    private void cast() {
        if (sent) return;
        sent = true;
        if (hover >= 0) {
            boolean hard = minecraft != null && minecraft.player != null && minecraft.player.isShiftKeyDown()
                    || hasShiftDown();
            TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.FlarialCast(SLICES[hover][0], hard));
        }
        onClose();
    }
}
