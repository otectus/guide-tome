package com.otectus.guidetome.network;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.IGuideTomeData;
import com.otectus.guidetome.capability.GuideTomeCapabilities;
import com.otectus.guidetome.impl.RequestLimits;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client-to-server request to switch ambient absorption on or off for the sender.
 *
 * <p>Absolute, not a flip: applying a received state must be idempotent.
 */
public record SetAbsorptionPausedPacket(boolean paused) implements CustomPacketPayload {

    public static final Type<SetAbsorptionPausedPacket> TYPE =
            new Type<>(GuideTome.id("set_absorption_paused"));

    public static final StreamCodec<ByteBuf, SetAbsorptionPausedPacket> STREAM_CODEC =
            ByteBufCodecs.BOOL.map(SetAbsorptionPausedPacket::new, SetAbsorptionPausedPacket::paused);

    public static void handle(SetAbsorptionPausedPacket msg, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            GuideTomeCapabilities.get(player)
                    .ifPresent(data -> apply(player, data, msg.paused));
        }
    }

    private static void apply(ServerPlayer player, IGuideTomeData data, boolean paused) {
        long now = player.server == null ? 0L : player.server.getTickCount();
        if (!RequestLimits.allow(RequestLimits.Kind.PAUSE, player, now)) {
            respond(player, data);
            return;
        }
        boolean changed = data.isAbsorptionPaused() != paused;
        data.setAbsorptionPaused(paused);
        respond(player, data);
        if (changed) {
            player.displayClientMessage(Component.translatable(
                    paused ? "guidetome.absorb.paused" : "guidetome.absorb.resumed"), false);
        }
    }

    private static void respond(ServerPlayer player, IGuideTomeData data) {
        GuideTomeNetwork.sendTo(player, new SyncAbsorptionPausedPacket(data.isAbsorptionPaused()));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
