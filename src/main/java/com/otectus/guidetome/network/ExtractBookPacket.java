package com.otectus.guidetome.network;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.impl.BookExtraction;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client-to-server request to turn one unlocked entry back into a physical book. */
public record ExtractBookPacket(BookKey key) implements CustomPacketPayload {

    public static final Type<ExtractBookPacket> TYPE =
            new Type<>(GuideTome.id("extract_book"));

    public static final StreamCodec<ByteBuf, ExtractBookPacket> STREAM_CODEC =
            BookKey.STREAM_CODEC.map(ExtractBookPacket::new, ExtractBookPacket::key);

    public static void handle(ExtractBookPacket msg, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            BookExtraction.extract(player, msg.key);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
