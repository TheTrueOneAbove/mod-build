package com.trueoneabove.client.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.options.OptionsScreen;

/**
 * Development only (runs only with -Dfabric.client.gametest): a real client in a real world, through the mod's
 * render paths, with screenshots to look at. Not a substitute for playing.
 */
public class ClientSmoke implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getConnection().waitForChunksRender();
            sp.getServer().runCommand("time set day");
            ctx.waitTicks(40);
            ctx.takeScreenshot("toa-01-overworld");

            // Flatlas armor, seen from the front
            for (String slot : new String[]{"head:flatlas_helmet", "chest:flatlas_chestplate", "legs:flatlas_leggings", "feet:flatlas_boots"}) {
                String[] p = slot.split(":");
                sp.getServer().runCommand("item replace entity @a armor." + p[0] + " with trueoneabove:" + p[1]);
            }
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
            ctx.waitTicks(20);
            ctx.takeScreenshot("toa-02-flatlas");
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

            // the mod menu, from Options
            ctx.setScreen(() -> new OptionsScreen(null, ctx.computeOnClient(mc -> mc.options), false));
            ctx.waitTicks(5);
            ctx.takeScreenshot("toa-03-options");
            ctx.clickScreenButton("TheTrueOneAbove");
            ctx.waitTicks(30);
            ctx.takeScreenshot("toa-04-menu");
            ctx.setScreen(() -> null);

            // JayRSky's sky
            sp.getServer().runCommand("effect give @a minecraft:slow_falling 60 0 true");
            sp.getServer().runCommand("execute in trueoneabove:jayrsky run tp @a 0 300 0");
            ctx.waitTicks(60);
            sp.getConnection().waitForChunksRender();
            ctx.runOnClient(mc -> { if (mc.player != null) { mc.player.setXRot(-20f); mc.player.setYRot(200f); } });
            ctx.waitTicks(20);
            ctx.takeScreenshot("toa-05-jayrsky");

            // the Gate of Babylon: Atlas armor, power, hold Alt
            sp.getServer().runCommand("execute in minecraft:overworld run tp @a 0 100 0");
            ctx.waitTicks(60);
            sp.getServer().runCommand("below @a");
            for (String slot : new String[]{"head:atlas_helmet", "chest:atlas_chestplate", "legs:atlas_leggings", "feet:atlas_boots"}) {
                String[] p = slot.split(":");
                sp.getServer().runCommand("item replace entity @a armor." + p[0] + " with trueoneabove:" + p[1]);
            }
            sp.getServer().runCommand("summon minecraft:zombie ~ ~ ~8");
            ctx.waitTicks(10);

            // every other Alt ability: hold, look, let go, look
            for (com.trueoneabove.ability.Ability a : com.trueoneabove.ability.Ability.values()) {
                if (a == com.trueoneabove.ability.Ability.GATE) continue;
                ctx.runOnClient(mc -> com.trueoneabove.TOAConfig.ALT_ABILITY.set(a));
                sp.getServer().runCommand("execute as @a at @s run summon minecraft:zombie ^ ^ ^12");
                ctx.runOnClient(mc -> { if (mc.player != null) mc.player.setXRot(10f); });
                int hold = a == com.trueoneabove.ability.Ability.ATOMIC ? 400 : a == com.trueoneabove.ability.Ability.SUPERNOVA ? 160
                        : a == com.trueoneabove.ability.Ability.FUGA ? 220 : a == com.trueoneabove.ability.Ability.SILENT_GATE ? 2 : 100;
                ctx.getInput().holdKey(com.trueoneabove.client.ClientEvents.GATE_KEY);
                ctx.waitTicks(Math.max(1, hold - 10));
                ctx.takeScreenshot("toa-ab-" + a.name().toLowerCase(java.util.Locale.ROOT) + "-1");
                ctx.waitTicks(Math.min(10, hold));
                ctx.getInput().releaseKey(com.trueoneabove.client.ClientEvents.GATE_KEY);
                ctx.waitTicks(40);
                ctx.takeScreenshot("toa-ab-" + a.name().toLowerCase(java.util.Locale.ROOT) + "-2");
                ctx.waitTicks(a == com.trueoneabove.ability.Ability.SILENT_GATE ? 500 : 120);
            }
            ctx.runOnClient(mc -> com.trueoneabove.TOAConfig.ALT_ABILITY.set(com.trueoneabove.ability.Ability.GATE));

            ctx.getInput().holdKeyFor(com.trueoneabove.client.ClientEvents.GATE_KEY, 20);
            for (int i = 0; i < 6; i++) {
                ctx.waitTicks(60);
                ctx.takeScreenshot("toa-06-gate-" + i);
            }
        }
    }
}
