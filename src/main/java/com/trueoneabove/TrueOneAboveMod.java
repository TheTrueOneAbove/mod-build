package com.trueoneabove;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

@Mod(TrueOneAboveMod.MODID)
public class TrueOneAboveMod {
    public static final String MODID = "trueoneabove";
    private static final String PROTOCOL_VERSION = "19";
    public static final SimpleChannel PACKET_HANDLER = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    /** Only this account can use the abilities. */
    public static final String CHOSEN_NAME = "TheTrueOneAbove";

    /** The account itself. */
    public static boolean isTheAccount(net.minecraft.world.entity.player.Player p) {
        return p != null && CHOSEN_NAME.equalsIgnoreCase(p.getGameProfile().getName());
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

    public TrueOneAboveMod() {
        ModContent.register(FMLJavaModLoadingContext.get().getModEventBus());
        MinecraftForge.EVENT_BUS.register(new ServerEvents());
        MinecraftForge.EVENT_BUS.register(new WonderlandLink());
        MinecraftForge.EVENT_BUS.register(new WonderlandOptimizer());
        MinecraftForge.EVENT_BUS.register(new com.trueoneabove.teto.TetoCurse());
        Packets.register(PACKET_HANDLER);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, TOAConfig.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, TOAServerConfig.SPEC);
    }
}
