package com.otectus.guidetome.event;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.GuideTomeConfig;
import com.otectus.guidetome.capability.GuideTomeCapabilities;
import com.otectus.guidetome.impl.TomeGrant;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

@EventBusSubscriber(modid = GuideTome.MOD_ID)
public final class FirstJoinHandler {

    private FirstJoinHandler() {}

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        if (GuideTomeConfig.COMMON.grantTomeOnFirstJoin.get()) {
            GuideTomeCapabilities.get(sp).ifPresent(data -> {
                if (!data.hasReceivedTome()) {
                    TomeGrant.give(sp);
                    data.setReceivedTome(true);
                    CapabilityEvents.syncTo(sp);
                }
            });
        }
        // Run an immediate sweep so books already in the player's inventory are
        // absorbed at login rather than waiting up to one sweep interval.
        sp.server.execute(() -> ServerTickHandler.sweep(sp));
    }
}
