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
    private static final String PROTOCOL_VERSION = "2";
    public static final SimpleChannel PACKET_HANDLER = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    public TrueOneAboveMod() {
        MinecraftForge.EVENT_BUS.register(new ServerEvents());
        Packets.register(PACKET_HANDLER);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, TOAConfig.SPEC);
    }
}
