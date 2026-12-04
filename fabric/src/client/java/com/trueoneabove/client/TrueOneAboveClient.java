package com.trueoneabove.client;

import com.trueoneabove.TrueOneAboveMod;
import net.fabricmc.api.ClientModInitializer;

/** Client entrypoint. */
public final class TrueOneAboveClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        TrueOneAboveMod.LOGGER.info("TheTrueOneAbove client starting");
    }
}
