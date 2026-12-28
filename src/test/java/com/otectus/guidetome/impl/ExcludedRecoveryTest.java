package com.otectus.guidetome.impl;

import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.capability.GuideTomeData;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the non-destructive half of the exclusion cleanup: {@code /guidetome recover} hands the
 * item back instead of deleting the entry.
 *
 * <p>The invariant worth pinning is the one a player notices: an entry leaves the library only if
 * the item actually reached them, and the item that reaches them is marked so the next inventory
 * sweep does not immediately take it back — which would make the whole command look like a no-op.
 */
class ExcludedRecoveryTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static BookKey key(String path) {
        return new BookKey(ResourceLocation.fromNamespaceAndPath("guidetome", "test"),
                ResourceLocation.fromNamespaceAndPath("guidetome", path));
    }

    private static List<AbsorptionPolicy.ExcludedEntry> entries(BookKey... keys) {
        List<AbsorptionPolicy.ExcludedEntry> list = new ArrayList<>();
        for (BookKey k : keys) {
            list.add(new AbsorptionPolicy.ExcludedEntry(k, AbsorptionPolicy.Reason.FUNCTIONAL_ITEM));
        }
        return list;
    }

    @Test
    void aDeliveredEntryLeavesTheLibraryAndTheItemIsMarked() {
        GuideTomeData data = new GuideTomeData();
        BookKey key = key("delivered");
        data.unlockBook(key, new ItemStack(Items.BOOK));
        assertFalse(AbsorptionPolicy.isExtracted(data.getBookStack(key)),
                "the retained stack must not have been marked before recovery");

        List<ItemStack> delivered = new ArrayList<>();
        ExcludedRecovery.Result result = ExcludedRecovery.recover(data, entries(key), stack -> {
            delivered.add(stack);
            return true;
        });

        assertEquals(new ExcludedRecovery.Result(1, 0, 0), result);
        assertFalse(data.hasBook(key), "a delivered entry must be removed from the library");
        assertEquals(1, delivered.size());
        assertTrue(AbsorptionPolicy.isExtracted(delivered.get(0)),
                "the returned item must carry the extraction marker or the sweep would re-absorb it");
    }

    @Test
    void aFailedDeliveryKeepsTheEntry() {
        GuideTomeData data = new GuideTomeData();
        BookKey key = key("undeliverable");
        data.unlockBook(key, new ItemStack(Items.BOOK));

        ExcludedRecovery.Result result = ExcludedRecovery.recover(data, entries(key), stack -> false);

        assertEquals(new ExcludedRecovery.Result(0, 1, 0), result);
        assertTrue(data.hasBook(key),
                "an item that never reached the player must still be recoverable from the library");
    }

    @Test
    void anEntryWithNoRetainedStackIsSkipped() {
        GuideTomeData data = new GuideTomeData();
        BookKey key = key("legacy");
        data.unlockBook(key);

        ExcludedRecovery.Result result = ExcludedRecovery.recover(data, entries(key), stack -> true);

        assertEquals(new ExcludedRecovery.Result(0, 0, 1), result);
        assertTrue(data.hasBook(key), "there was nothing to give back, so nothing may be removed");
    }

    @Test
    void mixedOutcomesAreCountedSeparately() {
        GuideTomeData data = new GuideTomeData();
        BookKey ok = key("ok");
        BookKey refused = key("refused");
        BookKey legacy = key("legacy");
        data.unlockBook(ok, new ItemStack(Items.BOOK));
        data.unlockBook(refused, new ItemStack(Items.PAPER));
        data.unlockBook(legacy);

        ExcludedRecovery.Result result = ExcludedRecovery.recover(data, entries(ok, refused, legacy),
                stack -> stack.is(Items.BOOK));

        assertEquals(new ExcludedRecovery.Result(1, 1, 1), result);
        assertFalse(data.hasBook(ok));
        assertTrue(data.hasBook(refused));
        assertTrue(data.hasBook(legacy));
    }
}
