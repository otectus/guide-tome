package com.otectus.guidetome.network;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.IGuideTomeData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Full authoritative library synchronization from server to client.
 *
 * <p>Uses {@link RegistryFriendlyByteBuf} and {@link ItemStack#OPTIONAL_STREAM_CODEC} directly so
 * every retained book stack's 1.21.1 data components decode with the connection's registry access
 * even if the packet arrives at login before the client level is ready.
 */
public record SyncDataPacket(
        List<Map.Entry<BookKey, ItemStack>> books,
        List<BookKey> favorites,
        boolean receivedTome,
        int stashedTomes,
        boolean absorptionPaused) implements CustomPacketPayload {

    /** Hard cap protecting against corrupted or malicious sync counts. */
    public static final int MAX_BOOKS = 16384;

    public static final Type<SyncDataPacket> TYPE =
            new Type<>(GuideTome.id("sync_data"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncDataPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public SyncDataPacket decode(RegistryFriendlyByteBuf buf) {
                    int bookCount = buf.readVarInt();
                    if (bookCount < 0 || bookCount > MAX_BOOKS) {
                        throw new IllegalArgumentException(
                                "SyncDataPacket declared " + bookCount + " books (limit " + MAX_BOOKS + ")");
                    }
                    List<Map.Entry<BookKey, ItemStack>> books = new ArrayList<>(Math.min(bookCount, 64));
                    for (int i = 0; i < bookCount; i++) {
                        BookKey key = BookKey.STREAM_CODEC.decode(buf);
                        ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
                        books.add(new AbstractMap.SimpleImmutableEntry<>(key, stack));
                    }

                    int favCount = buf.readVarInt();
                    if (favCount < 0 || favCount > MAX_BOOKS) {
                        throw new IllegalArgumentException(
                                "SyncDataPacket declared " + favCount + " favorites (limit " + MAX_BOOKS + ")");
                    }
                    List<BookKey> favorites = new ArrayList<>(Math.min(favCount, 32));
                    for (int i = 0; i < favCount; i++) {
                        favorites.add(BookKey.STREAM_CODEC.decode(buf));
                    }

                    boolean receivedTome = buf.readBoolean();
                    int stashedTomes = buf.readVarInt();
                    boolean absorptionPaused = buf.readBoolean();
                    return new SyncDataPacket(List.copyOf(books), List.copyOf(favorites),
                            receivedTome, Math.max(0, stashedTomes), absorptionPaused);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, SyncDataPacket msg) {
                    int bookCount = Math.min(msg.books.size(), MAX_BOOKS);
                    buf.writeVarInt(bookCount);
                    for (int i = 0; i < bookCount; i++) {
                        Map.Entry<BookKey, ItemStack> entry = msg.books.get(i);
                        BookKey.STREAM_CODEC.encode(buf, entry.getKey());
                        ItemStack stack = entry.getValue();
                        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, stack == null ? ItemStack.EMPTY : stack);
                    }

                    int favCount = Math.min(msg.favorites.size(), MAX_BOOKS);
                    buf.writeVarInt(favCount);
                    for (int i = 0; i < favCount; i++) {
                        BookKey.STREAM_CODEC.encode(buf, msg.favorites.get(i));
                    }

                    buf.writeBoolean(msg.receivedTome);
                    buf.writeVarInt(Math.max(0, msg.stashedTomes));
                    buf.writeBoolean(msg.absorptionPaused);
                }
            };

    public static SyncDataPacket fromData(IGuideTomeData data) {
        List<Map.Entry<BookKey, ItemStack>> books = new ArrayList<>();
        for (BookKey key : data.getBooks()) {
            books.add(new AbstractMap.SimpleImmutableEntry<>(key, data.getBookStack(key)));
        }
        return new SyncDataPacket(
                List.copyOf(books),
                List.copyOf(data.getFavorites()),
                data.hasReceivedTome(),
                data.getStashedTomes(),
                data.isAbsorptionPaused());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
