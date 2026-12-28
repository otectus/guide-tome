package com.otectus.guidetome.network;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class GuideTomeNetwork {

    /**
     * Network protocol version, kept in sync with the Forge 1.20.1 release line ({@code "6"}).
     * NeoForge enforces exact version negotiation on the payload registrar so mismatched peers are
     * rejected cleanly at login rather than misinterpreting payloads.
     */
    public static final String PROTOCOL_VERSION = "6";

    private GuideTomeNetwork() {}

    public static void register(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);

        registrar.playToClient(
                SyncDataPacket.TYPE,
                SyncDataPacket.STREAM_CODEC,
                (payload, ctx) -> {
                    if (FMLEnvironment.dist.isClient()) {
                        com.otectus.guidetome.client.ClientPayloadHandlers.handleSyncData(payload, ctx);
                    }
                });

        registrar.playToClient(
                UnlockBookPacket.TYPE,
                UnlockBookPacket.STREAM_CODEC,
                (payload, ctx) -> {
                    if (FMLEnvironment.dist.isClient()) {
                        com.otectus.guidetome.client.ClientPayloadHandlers.handleUnlockBook(payload, ctx);
                    }
                });

        registrar.playToServer(
                OpenBookPacket.TYPE,
                OpenBookPacket.STREAM_CODEC,
                OpenBookPacket::handle);

        registrar.playToServer(
                ToggleFavoritePacket.TYPE,
                ToggleFavoritePacket.STREAM_CODEC,
                ToggleFavoritePacket::handle);

        registrar.playToServer(
                ExtractBookPacket.TYPE,
                ExtractBookPacket.STREAM_CODEC,
                ExtractBookPacket::handle);

        registrar.playToClient(
                SyncBookDefsPacket.TYPE,
                SyncBookDefsPacket.STREAM_CODEC,
                SyncBookDefsPacket::handle);

        registrar.playToClient(
                SyncFavoritePacket.TYPE,
                SyncFavoritePacket.STREAM_CODEC,
                (payload, ctx) -> {
                    if (FMLEnvironment.dist.isClient()) {
                        com.otectus.guidetome.client.ClientPayloadHandlers.handleSyncFavorite(payload, ctx);
                    }
                });

        registrar.playToServer(
                CopyBookPacket.TYPE,
                CopyBookPacket.STREAM_CODEC,
                CopyBookPacket::handle);

        registrar.playToServer(
                SetAbsorptionPausedPacket.TYPE,
                SetAbsorptionPausedPacket.STREAM_CODEC,
                SetAbsorptionPausedPacket::handle);

        registrar.playToClient(
                SyncAbsorptionPausedPacket.TYPE,
                SyncAbsorptionPausedPacket.STREAM_CODEC,
                (payload, ctx) -> {
                    if (FMLEnvironment.dist.isClient()) {
                        com.otectus.guidetome.client.ClientPayloadHandlers.handleSyncAbsorptionPaused(payload, ctx);
                    }
                });
    }

    public static void sendTo(ServerPlayer player, CustomPacketPayload payload) {
        if (player == null || player.connection == null) return;
        PacketDistributor.sendToPlayer(player, payload);
    }

    public static void sendToServer(CustomPacketPayload payload) {
        PacketDistributor.sendToServer(payload);
    }
}
