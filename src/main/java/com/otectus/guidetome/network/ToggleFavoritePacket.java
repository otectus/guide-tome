package com.otectus.guidetome.network;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.GuideTomeConfig;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.IGuideTomeData;
import com.otectus.guidetome.capability.GuideTomeCapabilities;
import com.otectus.guidetome.impl.RequestLimits;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client-to-server request to flip a book's favorite flag. The server is authoritative: it toggles
 * only if the player has the book unlocked, then answers with that book's state via a fixed-size
 * {@link SyncFavoritePacket}.
 */
public record ToggleFavoritePacket(BookKey key) implements CustomPacketPayload {

    public static final Type<ToggleFavoritePacket> TYPE =
            new Type<>(GuideTome.id("toggle_favorite"));

    public static final StreamCodec<ByteBuf, ToggleFavoritePacket> STREAM_CODEC =
            BookKey.STREAM_CODEC.map(ToggleFavoritePacket::new, ToggleFavoritePacket::key);

    public static void handle(ToggleFavoritePacket msg, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        GuideTomeCapabilities.get(player).ifPresent(data -> {
            if (!allowed(player)) {
                respond(player, msg.key, data);
                return;
            }
            data.toggleFavorite(msg.key);
            respond(player, msg.key, data);
        });
    }

    private static boolean allowed(ServerPlayer player) {
        long now = player.server == null ? 0L : player.server.getTickCount();
        return RequestLimits.allowFavoriteToggle(
                player, now, GuideTomeConfig.COMMON.maxFavoriteTogglesPerSecond.get());
    }

    private static void respond(ServerPlayer player, BookKey key, IGuideTomeData data) {
        GuideTomeNetwork.sendTo(player, new SyncFavoritePacket(key, data.isFavorite(key)));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
