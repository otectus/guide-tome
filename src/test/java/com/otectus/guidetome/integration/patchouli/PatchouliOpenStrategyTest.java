package com.otectus.guidetome.integration.patchouli;

import com.otectus.guidetome.api.BookKey;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the opener resolution behind {@code describeOpen}. The dangerous mistake here is treating a
 * Patchouli <em>book</em> id as an item id: the coincidence test uses a book id that is also a real
 * item id and proves the item is never reached. The generic-book cases matter because replaying the
 * generic item's use would open the same GUI a second time.
 */
class PatchouliOpenStrategyTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final BookKey KEY =
            new BookKey(PatchouliGuideAdapter.SYSTEM_ID, new ResourceLocation("botania", "lexicon"));
    private static final BookKey OTHER_KEY =
            new BookKey(PatchouliGuideAdapter.SYSTEM_ID, new ResourceLocation("ars_nouveau", "worn_notebook"));

    /** Custom-book stand-in: a plain book carrying the Patchouli book tag the fake identify reads. */
    private static ItemStack tagged(BookKey key) {
        ItemStack stack = new ItemStack(Items.BOOK);
        stack.getOrCreateTag().putString(PatchouliGuideAdapter.NBT_BOOK_KEY, key.bookId().toString());
        return stack;
    }

    /** Generic-book stand-in; the injected predicate, not the item id, is what marks it generic. */
    private static ItemStack generic(BookKey key) {
        ItemStack stack = new ItemStack(Items.PAPER);
        stack.getOrCreateTag().putString(PatchouliGuideAdapter.NBT_BOOK_KEY, key.bookId().toString());
        return stack;
    }

    private static final Function<ItemStack, Optional<BookKey>> IDENTIFY = stack -> {
        if (stack == null || stack.isEmpty() || stack.getTag() == null) return Optional.empty();
        String raw = stack.getTag().getString(PatchouliGuideAdapter.NBT_BOOK_KEY);
        if (raw.isEmpty()) return Optional.empty();
        ResourceLocation bookId = ResourceLocation.tryParse(raw);
        return bookId == null ? Optional.empty()
                : Optional.of(new BookKey(PatchouliGuideAdapter.SYSTEM_ID, bookId));
    };

    private static final Predicate<ItemStack> IS_GENERIC = stack -> stack.getItem() == Items.PAPER;

    private static Function<ResourceLocation, ItemStack> canonical(ItemStack stack) {
        return id -> stack;
    }

    @Test
    void retainedGenericStackOpensDirectly() {
        Optional<ItemStack> opener = PatchouliGuideAdapter.resolveNativeOpener(
                KEY, generic(KEY), IDENTIFY, canonical(ItemStack.EMPTY), IS_GENERIC);
        assertTrue(opener.isEmpty(), "generic retained book must open through Patchouli directly");
    }

    @Test
    void genericCanonicalStackOpensDirectly() {
        Optional<ItemStack> opener = PatchouliGuideAdapter.resolveNativeOpener(
                KEY, ItemStack.EMPTY, IDENTIFY, canonical(generic(KEY)), IS_GENERIC);
        assertTrue(opener.isEmpty(), "generic canonical book must open through Patchouli directly");
    }

    @Test
    void validRetainedCustomStackYieldsSingleCopy() {
        ItemStack retained = tagged(KEY);
        retained.setCount(7);

        ItemStack opener = PatchouliGuideAdapter.resolveNativeOpener(
                KEY, retained, IDENTIFY, canonical(ItemStack.EMPTY), IS_GENERIC).orElseThrow();

        assertEquals(1, opener.getCount());
        assertSame(retained.getItem(), opener.getItem());
        assertEquals(retained.getTag(), opener.getTag());
        assertNotSame(retained, opener, "the opener must be a copy, never the stored stack");
        assertEquals(7, retained.getCount(), "the retained stack must not be mutated");
    }

    @Test
    void emptyRetainedFallsBackToCanonicalCustomStack() {
        ItemStack opener = PatchouliGuideAdapter.resolveNativeOpener(
                KEY, ItemStack.EMPTY, IDENTIFY, canonical(tagged(KEY)), IS_GENERIC).orElseThrow();

        assertEquals(1, opener.getCount());
        assertSame(Items.BOOK, opener.getItem());
    }

    @Test
    void retainedForAnotherBookIsRejectedAndCanonicalWins() {
        ItemStack opener = PatchouliGuideAdapter.resolveNativeOpener(
                KEY, tagged(OTHER_KEY), IDENTIFY, canonical(tagged(KEY)), IS_GENERIC).orElseThrow();

        assertEquals(1, opener.getCount());
        assertEquals(KEY.bookId().toString(),
                opener.getTag().getString(PatchouliGuideAdapter.NBT_BOOK_KEY));
    }

    @Test
    void canonicalForAnotherBookIsRejected() {
        Optional<ItemStack> opener = PatchouliGuideAdapter.resolveNativeOpener(
                KEY, ItemStack.EMPTY, IDENTIFY, canonical(tagged(OTHER_KEY)), IS_GENERIC);
        assertTrue(opener.isEmpty());
    }

    @Test
    void missingCanonicalStackOpensDirectly() {
        assertTrue(PatchouliGuideAdapter.resolveNativeOpener(
                KEY, ItemStack.EMPTY, IDENTIFY, canonical(ItemStack.EMPTY), IS_GENERIC).isEmpty());
        assertTrue(PatchouliGuideAdapter.resolveNativeOpener(
                KEY, ItemStack.EMPTY, IDENTIFY, canonical(null), IS_GENERIC).isEmpty());
    }

    /**
     * {@code minecraft:book} is a valid item id as well as a plausible book id. If the resolution
     * ever fell back to the item registry, this would hand back a real book stack.
     */
    @Test
    void bookIdThatCoincidesWithAnItemIdIsNeverResolvedAsAnItem() {
        BookKey coincidence = new BookKey(PatchouliGuideAdapter.SYSTEM_ID,
                new ResourceLocation("minecraft", "book"));

        Optional<ItemStack> opener = PatchouliGuideAdapter.resolveNativeOpener(
                coincidence, ItemStack.EMPTY, stack -> Optional.empty(),
                canonical(ItemStack.EMPTY), IS_GENERIC);

        assertTrue(opener.isEmpty(), "a book id must never be looked up in the item registry");
    }
}
