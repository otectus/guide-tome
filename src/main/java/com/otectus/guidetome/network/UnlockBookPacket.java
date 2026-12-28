package com.otectus.guidetome.network;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.BookKey;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

public record UnlockBookPacket(BookKey key, ItemStack stack) implements CustomPacketPayload {

    public static final Type<UnlockBookPacket> TYPE =
            new Type<>(GuideTome.id("unlock_book"));

    public static final StreamCodec<RegistryFriendlyByteBuf, UnlockBookPacket> STREAM_CODEC =
            StreamCodec.composite(
                    BookKey.STREAM_CODEC, UnlockBookPacket::key,
                    ItemStack.OPTIONAL_STREAM_CODEC, p -> p.stack == null ? ItemStack.EMPTY : p.stack,
                    UnlockBookPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
