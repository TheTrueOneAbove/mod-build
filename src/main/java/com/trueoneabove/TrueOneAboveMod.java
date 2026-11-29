package com.trueoneabove;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

@Mod(TrueOneAboveMod.MODID)
public class TrueOneAboveMod {
    public static final String MODID = "trueoneabove";
    private static final String PROTOCOL_VERSION = "5";
    public static final SimpleChannel PACKET_HANDLER = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    /** Only this account can use the abilities. */
    public static final String CHOSEN_NAME = "TheTrueOneAbove";

    public static boolean isChosen(net.minecraft.world.entity.player.Player p) {
        return p != null && CHOSEN_NAME.equalsIgnoreCase(p.getGameProfile().getName());
    }

    public TrueOneAboveMod() {
        MinecraftForge.EVENT_BUS.register(new ServerEvents());
        Packets.register(PACKET_HANDLER);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, TOAConfig.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, TOAServerConfig.SPEC);
    }
}
