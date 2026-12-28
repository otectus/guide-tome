package com.otectus.guidetome;

import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.capability.GuideTomeData;
import com.otectus.guidetome.network.SyncDataPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the 1.21.1 structured {@link SyncDataPacket} payload codec: retained stacks with data
 * components, favorites, and player flags must survive a RegistryFriendlyByteBuf round-trip
 * without depending on a live ClientLevel, and hostile counts must fail fast before allocating.
 */
class SyncDataPacketTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static RegistryFriendlyByteBuf buf() {
        return new RegistryFriendlyByteBuf(
                Unpooled.buffer(), TestFixtures.registryAccess(), ConnectionType.NEOFORGE);
    }

    @Test
    void fullSyncRoundTripPreservesStacksComponentsFavoritesAndFlags() {
        BookKey writtenKey = new BookKey(
                ResourceLocation.fromNamespaceAndPath("guidetome", "vanilla"),
                ResourceLocation.fromNamespaceAndPath("minecraft", "written_book/abcd1234"));
        BookKey keyOnly = new BookKey(
                ResourceLocation.fromNamespaceAndPath("guidetome", "patchouli"),
                ResourceLocation.fromNamespaceAndPath("botania", "lexicon"));

        GuideTomeData server = new GuideTomeData();
        ItemStack written = TestFixtures.writtenBook("Field Guide", "Otectus", "Page 1", "Page 2");
        TestFixtures.putCustomData(written, tag -> tag.putString("edition", "1.21.1"));
        server.unlockBook(writtenKey, written);
        server.unlockBook(keyOnly);
        server.toggleFavorite(writtenKey);
        server.setReceivedTome(true);
        server.setStashedTomes(2);
        server.setAbsorptionPaused(true);

        RegistryFriendlyByteBuf b = buf();
        SyncDataPacket.STREAM_CODEC.encode(b, SyncDataPacket.fromData(server));
        SyncDataPacket decoded = SyncDataPacket.STREAM_CODEC.decode(b);
        assertEquals(0, b.readableBytes(), "decoder must consume the full payload");

        GuideTomeData client = new GuideTomeData();
        client.applySync(decoded.books(), decoded.favorites(),
                decoded.receivedTome(), decoded.stashedTomes(), decoded.absorptionPaused());

        assertEquals(2, client.bookCount());
        assertTrue(client.hasBook(writtenKey));
        assertTrue(client.hasBook(keyOnly));
        assertTrue(client.isFavorite(writtenKey));
        assertTrue(client.hasReceivedTome());
        assertEquals(2, client.getStashedTomes());
        assertTrue(client.isAbsorptionPaused());
        ItemStack syncedStack = client.getBookStack(writtenKey);
        assertEquals("Field Guide", syncedStack.getHoverName().getString());
        assertEquals("1.21.1", TestFixtures.customData(syncedStack).getString("edition"));
    }

    @Test
    void hostileBookCountFailsFastBeforeAllocating() {
        RegistryFriendlyByteBuf b = buf();
        b.writeVarInt(SyncDataPacket.MAX_BOOKS + 1);
        assertThrows(IllegalArgumentException.class, () -> SyncDataPacket.STREAM_CODEC.decode(b));
    }

    @Test
    void negativeBookCountIsRejected() {
        RegistryFriendlyByteBuf b = buf();
        b.writeVarInt(-1);
        assertThrows(IllegalArgumentException.class, () -> SyncDataPacket.STREAM_CODEC.decode(b));
    }
}
