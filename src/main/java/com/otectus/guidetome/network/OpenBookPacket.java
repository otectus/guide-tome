package com.otectus.guidetome.network;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.api.GuideTomeAPI;
import com.otectus.guidetome.capability.GuideTomeCapabilities;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Optional;

/**
 * Client-to-server request to open a book from the tome. Lets adapters run their
 * server-side open logic (see {@link GuideSystemAdapter#openServer}) in addition to
 * the client-side {@link GuideSystemAdapter#open}, so books that open their GUI from
 * the server (e.g. Minecraft Comes Alive) re-open correctly.
 */
public record OpenBookPacket(BookKey key) implements CustomPacketPayload {

    public static final Type<OpenBookPacket> TYPE =
            new Type<>(GuideTome.id("open_book"));

    public static final StreamCodec<ByteBuf, OpenBookPacket> STREAM_CODEC =
            BookKey.STREAM_CODEC.map(OpenBookPacket::new, OpenBookPacket::key);

    public static void handle(OpenBookPacket msg, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        // Only open a book the player has actually unlocked.
        if (!GuideTomeAPI.isBookUnlocked(player, msg.key)) return;
        ItemStack sourceStack = GuideTomeCapabilities.get(player)
                .map(data -> data.getBookStack(msg.key)).orElse(ItemStack.EMPTY);
        Optional<GuideSystemAdapter> adapter = GuideTomeAPI.adapterFor(msg.key.systemId());
        adapter.ifPresent(a -> a.openServer(msg.key, player, sourceStack));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
