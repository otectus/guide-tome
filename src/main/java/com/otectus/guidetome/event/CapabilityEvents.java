package com.otectus.guidetome.event;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.capability.GuideTomeCapabilities;
import com.otectus.guidetome.capability.ModAttachments;
import com.otectus.guidetome.impl.TomeGrant;
import com.otectus.guidetome.network.GuideTomeNetwork;
import com.otectus.guidetome.network.SyncDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

@EventBusSubscriber(modid = GuideTome.MOD_ID)
public final class CapabilityEvents {

    private CapabilityEvents() {}

    /**
     * Runs at {@link EventPriority#LOW} so NeoForge's {@code AttachmentInternals#onPlayerClone}
     * (at {@code NORMAL}) has already copied {@link ModAttachments#PLAYER_DATA} (which declares
     * {@code copyOnDeath()}) onto {@code newPlayer} before we drain stashed soulbound tomes.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (!(event.getEntity() instanceof ServerPlayer newPlayer)) return;
        Player oldPlayer = event.getOriginal();

        // Defensive fallback if an automated test fires PlayerEvent.Clone without AttachmentInternals.
        if (ModAttachments.PLAYER_DATA.isBound()
                && oldPlayer.hasData(ModAttachments.PLAYER_DATA)
                && !newPlayer.hasData(ModAttachments.PLAYER_DATA)) {
            newPlayer.getData(ModAttachments.PLAYER_DATA)
                    .copyFrom(oldPlayer.getData(ModAttachments.PLAYER_DATA));
        }

        // Drain any tomes stashed during death (see SoulboundHandler) back to the new player.
        // Non-death clones never populate the stash so this branch is a no-op for dimension
        // changes / end-portal returns.
        GuideTomeCapabilities.get(newPlayer).ifPresent(newData -> {
            int stashed = newData.getStashedTomes();
            if (stashed > 0) {
                for (int i = 0; i < stashed; i++) {
                    TomeGrant.give(newPlayer);
                }
                newData.setStashedTomes(0);
            }
        });

        syncTo(newPlayer);
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncTo(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncTo(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncTo(sp);
        }
    }

    public static void syncTo(ServerPlayer player) {
        GuideTomeCapabilities.get(player).ifPresent(data ->
                GuideTomeNetwork.sendTo(player, SyncDataPacket.fromData(data)));
    }
}
