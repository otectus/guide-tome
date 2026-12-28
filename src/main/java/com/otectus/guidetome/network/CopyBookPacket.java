package com.otectus.guidetome.network;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.impl.BookCopy;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client-to-server request to duplicate one unlocked entry into a physical book, leaving the entry
 * in place. The server is authoritative about the cost and about whether copying is allowed at all.
 */
public record CopyBookPacket(BookKey key) implements CustomPacketPayload {

    public static final Type<CopyBookPacket> TYPE =
            new Type<>(GuideTome.id("copy_book"));

    public static final StreamCodec<ByteBuf, CopyBookPacket> STREAM_CODEC =
            BookKey.STREAM_CODEC.map(CopyBookPacket::new, CopyBookPacket::key);

    public static void handle(CopyBookPacket msg, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            BookCopy.copy(player, msg.key);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
