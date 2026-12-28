package com.otectus.guidetome.network;

import com.otectus.guidetome.GuideTome;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server-to-client authoritative state of the absorption pause flag.
 */
public record SyncAbsorptionPausedPacket(boolean paused) implements CustomPacketPayload {

    public static final Type<SyncAbsorptionPausedPacket> TYPE =
            new Type<>(GuideTome.id("sync_absorption_paused"));

    public static final StreamCodec<ByteBuf, SyncAbsorptionPausedPacket> STREAM_CODEC =
            ByteBufCodecs.BOOL.map(SyncAbsorptionPausedPacket::new, SyncAbsorptionPausedPacket::paused);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
