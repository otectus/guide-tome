package com.otectus.guidetome.network;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.BookKey;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server-to-client authoritative state of a single favorite flag.
 */
public record SyncFavoritePacket(BookKey key, boolean favorite) implements CustomPacketPayload {

    public static final Type<SyncFavoritePacket> TYPE =
            new Type<>(GuideTome.id("sync_favorite"));

    public static final StreamCodec<ByteBuf, SyncFavoritePacket> STREAM_CODEC =
            StreamCodec.composite(
                    BookKey.STREAM_CODEC, SyncFavoritePacket::key,
                    ByteBufCodecs.BOOL, SyncFavoritePacket::favorite,
                    SyncFavoritePacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
