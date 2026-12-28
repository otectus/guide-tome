package com.otectus.guidetome.client;

import com.otectus.guidetome.GuideTome;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/**
 * Resets client-only state when the player leaves a world or server.
 */
@EventBusSubscriber(modid = GuideTome.MOD_ID, value = Dist.CLIENT)
public final class ClientLifecycleHandler {

    private ClientLifecycleHandler() {}

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientDataCache.clear();
    }
}
