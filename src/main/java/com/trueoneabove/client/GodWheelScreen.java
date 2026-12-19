package com.trueoneabove.client;

import com.trueoneabove.Packets;
import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The acts of God, one column per tier. Read from The God Legacy at runtime (Events.ALL), so new acts show up by themselves.
 * Aim first: a player gets the act, a mob is smitten, nothing means it falls on you.
 */
public class GodWheelScreen extends Screen {
    /** Column order and heading per tier name. */
    private static final String[][] TIERS = {{"VERY_NEGATIVE", "Doom"}, {"NEGATIVE", "Wrath"}, {"NEUTRAL", "Watching"},
            {"POSITIVE", "Mercy"}, {"VERY_POSITIVE", "Blessings"}};
    private static final int[] TINT = {0xFF3B3B, 0xFF8A3D, 0xB8C6E2, 0x8FE3A0, 0xFFE27A};
    private static final int BW = 82, BH = 16, GAP = 4;

    private final List<List<String>> cols = new ArrayList<>();

    public GodWheelScreen() {
        super(Component.literal("Acts of God"));
        for (int i = 0; i < TIERS.length; i++) cols.add(new ArrayList<>());
        try {
            for (Object ev : (List<?>) Class.forName("com.zeny0.god.events.Events").getField("ALL").get(null)) {
                String tier = String.valueOf(ev.getClass().getMethod("tier").invoke(ev));
                String id = (String) ev.getClass().getMethod("id").invoke(ev);
                for (int i = 0; i < TIERS.length; i++) if (TIERS[i][0].equals(tier)) cols.get(i).add(id);
            }
        } catch (ReflectiveOperationException | LinkageError | ClassCastException ignored) {} // no God mod: an empty board
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        int x0 = (width - (TIERS.length * (BW + GAP) - GAP)) / 2, y0 = 52;
        for (int c = 0; c < cols.size(); c++) {
            List<String> ids = cols.get(c);
            for (int r = 0; r < ids.size(); r++) {
                String id = ids.get(r);
                addRenderableWidget(Button.builder(Component.literal(label(id)), b -> {
                    TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.GodCast(id));
                    onClose();
                }).bounds(x0 + c * (BW + GAP), y0 + r * (BH + GAP), BW, BH).build());
            }
        }
    }

    /** "fallen_angels" -> "Fallen Angels". */
    private static String label(String id) {
        StringBuilder b = new StringBuilder();
        for (String w : id.split("_")) if (!w.isEmpty()) b.append(b.length() > 0 ? " " : "").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        return b.toString();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, 0xB0050A16);
        g.drawCenteredString(font, "Acts of God", width / 2, 14, 0xFFF8FAFF);
        g.drawCenteredString(font, "Aim at a player for the act, a mob to smite it, or nothing to receive it.", width / 2, 26, 0xFFB8C6E2);
        int x0 = (width - (TIERS.length * (BW + GAP) - GAP)) / 2;
        for (int c = 0; c < TIERS.length; c++)
            g.drawCenteredString(font, TIERS[c][1], x0 + c * (BW + GAP) + BW / 2, 40, 0xFF000000 | TINT[c]);
        if (cols.stream().allMatch(List::isEmpty))
            g.drawCenteredString(font, "Needs The God Legacy mod in your mods folder.", width / 2, height / 2, 0xFFFF8A8A);
        super.render(g, mx, my, partial);
    }
}
