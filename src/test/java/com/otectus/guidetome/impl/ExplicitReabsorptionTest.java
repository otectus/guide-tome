package com.otectus.guidetome.impl;

import com.otectus.guidetome.TestFixtures;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.api.UnlockResult;
import com.otectus.guidetome.capability.GuideTomeData;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The deliberate reabsorption path: what it stores, what it consumes, and — just as important —
 * what it leaves alone. A player asking for a book back into the tome must never lose the item.
 */
class ExplicitReabsorptionTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final ResourceLocation GREEDY = ResourceLocation.fromNamespaceAndPath("guidetome", "config/greedy");

    private static final BookKey KEY = new BookKey(
            ResourceLocation.fromNamespaceAndPath("guidetome", "patchouli"),
            ResourceLocation.fromNamespaceAndPath("botania", "lexicon"));

    /** Claims every non-empty stack, so a rejection can only come from the safety gate. */
    private record AlwaysMatchAdapter(ResourceLocation systemId) implements GuideSystemAdapter {
        @Override public int priority() { return 900; }
        @Override public Optional<BookKey> identify(ItemStack stack) {
            return Optional.of(new BookKey(systemId, ResourceLocation.fromNamespaceAndPath("test", "matched")));
        }
        @Override public void open(BookKey key, Player clientPlayer) { }
    }

    @BeforeEach
    void registerGreedyAdapter() {
        AdapterRegistry.get().setConfigAdapters(List.of(new AlwaysMatchAdapter(GREEDY)));
    }

    /** The registry is a process-wide singleton; Gradle runs every test class in one JVM. */
    @AfterEach
    void clearGreedyAdapter() {
        AdapterRegistry.get().setConfigAdapters(List.of());
        AdapterRegistry.get().unregisterAdapter(GREEDY);
    }

    private static ItemStack markedBook(int count) {
        ItemStack stack = new ItemStack(Items.BOOK, count);
        TestFixtures.putCustomData(stack, tag -> tag.putString("foo", "bar"));
        AbsorptionPolicy.markExtracted(stack);
        return stack;
    }

    @Test
    void sanitizeStripsTheMarkerAndLeavesTheSourceAlone() {
        ItemStack source = markedBook(3);

        ItemStack retained = ExplicitReabsorption.sanitize(source);

        assertEquals(1, retained.getCount());
        assertFalse(AbsorptionPolicy.isExtracted(retained));
        assertEquals("bar", TestFixtures.customData(retained).getString("foo"), "unrelated custom_data is preserved");
        assertEquals(3, source.getCount());
        assertTrue(AbsorptionPolicy.isExtracted(source), "the source stack is never mutated");
    }

    @Test
    void aStoredBookNeverCarriesTheMarkerBackIntoTheLibrary() {
        GuideTomeData data = new GuideTomeData();
        data.unlockBook(KEY, new ItemStack(Items.BOOK));

        ItemStack extracted = data.getBookStack(KEY).copy();
        AbsorptionPolicy.markExtracted(extracted);
        data.unlockBook(KEY, ExplicitReabsorption.sanitize(extracted));

        ItemStack stored = data.getBookStack(KEY);
        assertFalse(AbsorptionPolicy.isExtracted(stored));

        // Extracting again marks a copy, not the library's stack.
        ItemStack second = stored.copy();
        AbsorptionPolicy.markExtracted(second);
        assertTrue(AbsorptionPolicy.isExtracted(second));
        assertFalse(AbsorptionPolicy.isExtracted(data.getBookStack(KEY)));
    }

    @Test
    void addedConsumesExactlyOne() {
        ItemStack source = markedBook(3);

        ExplicitReabsorption.Result result = ExplicitReabsorption.apply(
                source, stack -> Optional.of(KEY), (key, retained) -> UnlockResult.ADDED);

        assertEquals(ExplicitReabsorption.Outcome.STORED, result.outcome());
        assertEquals(KEY, result.key());
        assertEquals(2, source.getCount());
    }

    @Test
    void failedConsumesNothing() {
        ItemStack source = markedBook(2);

        ExplicitReabsorption.Result result = ExplicitReabsorption.apply(
                source, stack -> Optional.of(KEY), (key, retained) -> UnlockResult.FAILED);

        assertEquals(ExplicitReabsorption.Outcome.FAILED, result.outcome());
        assertEquals(2, source.getCount());
        assertTrue(AbsorptionPolicy.isExtracted(source));
    }

    @Test
    void aDuplicateIsLeftPhysical() {
        ItemStack source = markedBook(2);

        ExplicitReabsorption.Result result = ExplicitReabsorption.apply(
                source, stack -> Optional.of(KEY), (key, retained) -> UnlockResult.ALREADY_HAD);

        assertEquals(ExplicitReabsorption.Outcome.ALREADY_STORED, result.outcome());
        assertEquals(2, source.getCount());
    }

    @Test
    void anUnidentifiedStackIsNeverStored() {
        ItemStack source = markedBook(2);
        AtomicInteger stores = new AtomicInteger();

        ExplicitReabsorption.Result result = ExplicitReabsorption.apply(
                source, stack -> Optional.empty(), (key, retained) -> {
                    stores.incrementAndGet();
                    return UnlockResult.ADDED;
                });

        assertEquals(ExplicitReabsorption.Outcome.REJECTED, result.outcome());
        assertNull(result.key());
        assertEquals(0, stores.get(), "nothing is stored for an unidentified stack");
        assertEquals(2, source.getCount());
        assertTrue(AbsorptionPolicy.isExtracted(source));
    }

    @Test
    void anEmptySourceIsRejected() {
        ExplicitReabsorption.Result result = ExplicitReabsorption.apply(
                ItemStack.EMPTY, stack -> Optional.of(KEY), (key, retained) -> UnlockResult.ADDED);

        assertEquals(ExplicitReabsorption.Outcome.REJECTED, result.outcome());
    }

    @Test
    void theMarkerDoesNotBypassTheFunctionalVeto() {
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        AbsorptionPolicy.markExtracted(sword);

        ExplicitReabsorption.Result result = ExplicitReabsorption.apply(
                sword,
                AdapterRegistry.get()::identifyForExplicitAction,
                (key, retained) -> UnlockResult.ADDED);

        assertEquals(ExplicitReabsorption.Outcome.REJECTED, result.outcome());
        assertEquals(1, sword.getCount());
    }

    @Test
    void theResultCarriesTheBookName() {
        ItemStack source = markedBook(1);

        ExplicitReabsorption.Result result = ExplicitReabsorption.apply(
                source, stack -> Optional.of(KEY), (key, retained) -> UnlockResult.ADDED);

        assertEquals(new ItemStack(Items.BOOK).getHoverName(), result.bookName());
    }
}
