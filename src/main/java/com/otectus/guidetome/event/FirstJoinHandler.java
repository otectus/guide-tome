package com.otectus.guidetome.event;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.GuideTomeConfig;
import com.otectus.guidetome.capability.GuideTomeCapabilities;
import com.otectus.guidetome.impl.TomeGrant;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = GuideTome.MOD_ID)
public final class FirstJoinHandler {

    private FirstJoinHandler() {}

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        if (GuideTomeConfig.COMMON.grantTomeOnFirstJoin.get()) {
            sp.getCapability(GuideTomeCapabilities.PLAYER_DATA).ifPresent(data -> {
                if (!data.hasReceivedTome()) {
                    TomeGrant.give(sp);
                    data.setReceivedTome(true);
                    CapabilityEvents.syncTo(sp);
                }
            });
        }
        // Run an immediate sweep so books already in the player's inventory are
        // absorbed at login rather than waiting up to one sweep interval.
        // Deferred by one tick to let capabilities finish attaching.
        sp.server.execute(() -> ServerTickHandler.sweep(sp));
    }
}
