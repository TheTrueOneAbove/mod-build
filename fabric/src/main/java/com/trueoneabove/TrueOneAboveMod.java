package com.trueoneabove;

import net.fabricmc.api.ModInitializer;
import net.minecraft.server.MinecraftServer;

public class TrueOneAboveMod implements ModInitializer {
    public static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("trueoneabove");
    public static final String MODID = "trueoneabove";
    public static final com.trueoneabove.net.Channel PACKET_HANDLER = new com.trueoneabove.net.Channel();

    private static volatile MinecraftServer server;

    /** The running server (integrated or dedicated), or null. */
    public static MinecraftServer server() { return server; }

    public static void setServer(MinecraftServer s) { server = s; }

    /** Only this account can use the abilities. */
    public static final String CHOSEN_NAME = "TheTrueOneAbove";

    /** The account itself. */
    public static boolean isTheAccount(net.minecraft.world.entity.player.Player p) {
        return p != null && CHOSEN_NAME.equalsIgnoreCase(p.getGameProfile().name());
    }

    /**
     * Holds TheTrueOneAbove's power right now: the account itself once it has said "Let there be light" in this
     * world, or someone it granted with /below while they wear any Flarial or Atlas armor.
     */
    public static boolean isTheOne(net.minecraft.world.entity.player.Player p) {
        return p != null && ((isTheAccount(p) && Below.awake(p)) || (Below.granted(p) && Armor.pieces(p) > 0));
    }

    /** Anyone with any power: the account, or someone holding the Power of JayRSky (Flarial / Atlas). */
    public static boolean isChosen(net.minecraft.world.entity.player.Player p) {
        return p != null && (isTheOne(p) || Powers.hasAuthority(p));
    }

    @Override
    public void onInitialize() {
        TOAConfig.SPEC.load("trueoneabove-client.toml");
        TOAServerConfig.SPEC.load("trueoneabove-common.toml");
        ModContent.register();
        PlayerData.init();
        Packets.register();
        Events.register();
    }
}
