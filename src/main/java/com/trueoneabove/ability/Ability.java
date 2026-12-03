package com.trueoneabove.ability;

/**
 * What the Alt bind casts (chosen in the TheTrueOneAbove menu, Config tab). The Gate of Babylon keeps its own
 * packets (Packets.GateCast and friends); every other ability goes through Packets.AbilityInput.
 *
 * The abilities after GATE are ports of the God Wand mod's skills (MIT-licensed code, see THIRD_PARTY_NOTICES.md),
 * rebuilt for Forge 1.20.1 and drawn in this mod's own style.
 */
public enum Ability {
    GATE("Gate of Babylon", "Hold Alt: golden gates rain swords on your target.", true),
    SPATIAL_PATH("Spatial Path", "Hold Alt: toggle. Terrain parts around you, attacks and arrows can't touch you.", true),
    STONE_CANNON("Stone Cannon", "Hold Alt to charge a boulder, let go to fire it.", true),
    SINGULARITY("Singularity", "Hold Alt, let go: a violet star tears up the ground and holds it. Tap Alt to slam it shut.", true),
    EARTH_DRILL("Earth Drill", "Hold Alt (four stages), let go: the ground where you look climbs into the sky, twists into a red-hot drill and drives a pit straight down.", true),
    SUPERNOVA("Supernova", "Hold Alt 7 seconds, let go: a black star over your target peels up the ground, drags everything in and detonates.", true),
    ATOMIC("I am Atomic", "Hold Alt 19 seconds (rooted, untouchable), let go: a column of light 100 blocks wide burns out everything round you.", true),
    FUGA("Fuga", "Hold Alt 10 seconds (rooted, untouchable) to draw the flame arrow, let go to loose it: a column of fire where it strikes.", true),
    SILENT_GATE("Silent Gate", "Tap Alt: circles fill the sky and a vast gate comes down and opens (24s, rooted). Tap Alt again: every circle fires on hostile mobs.", true),
    PURPLE("Purple", "Hold Alt: Blue (let go and it stays). Hold Alt again for Red, let go to fire it into Blue: Hollow Purple. Hold Red past full: a purple shot.", true),
    BLOCK_DOMINION("Block Dominion", "Hold Alt: the ground round you tears loose, block by block, and circles you. Let go: they fire one after another where you look.", true);

    public final String title, help;
    /** Built in this version (the menu only offers these). */
    public final boolean ready;

    Ability(String title, String help, boolean ready) {
        this.title = title;
        this.help = help;
        this.ready = ready;
    }

    public static Ability byId(int id) {
        Ability[] v = values();
        return id >= 0 && id < v.length ? v[id] : GATE;
    }

    /** The next (or previous) ability the menu offers, skipping ones not built yet. */
    public Ability cycle(int dir) {
        Ability[] v = values();
        int i = ordinal();
        for (int n = 0; n < v.length; n++) {
            i = Math.floorMod(i + dir, v.length);
            if (v[i].ready) return v[i];
        }
        return this;
    }
}
