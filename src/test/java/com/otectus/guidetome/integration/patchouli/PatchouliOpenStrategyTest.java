package com.otectus.guidetome.integration.patchouli;

import com.otectus.guidetome.TestFixtures;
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
 * Pins the opener resolution behind {@code describeOpen} and legacy {@code custom_data}
 * identification fallback in {@link PatchouliGuideAdapter}.
 */
class PatchouliOpenStrategyTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final BookKey KEY = new BookKey(
            PatchouliGuideAdapter.SYSTEM_ID,
            ResourceLocation.fromNamespaceAndPath("botania", "lexicon"));
    private static final BookKey OTHER_KEY = new BookKey(
            PatchouliGuideAdapter.SYSTEM_ID,
            ResourceLocation.fromNamespaceAndPath("ars_nouveau", "worn_notebook"));

    private static ItemStack tagged(BookKey key) {
        ItemStack stack = new ItemStack(Items.BOOK);
        TestFixtures.putCustomData(stack, tag -> tag.putString(PatchouliGuideAdapter.NBT_BOOK_KEY, key.bookId().toString()));
        return stack;
    }

    private static ItemStack generic(BookKey key) {
        ItemStack stack = new ItemStack(Items.PAPER);
        TestFixtures.putCustomData(stack, tag -> tag.putString(PatchouliGuideAdapter.NBT_BOOK_KEY, key.bookId().toString()));
        return stack;
    }

    private static final Function<ItemStack, Optional<BookKey>> IDENTIFY = stack -> {
        if (stack == null || stack.isEmpty()) return Optional.empty();
        String raw = TestFixtures.customData(stack).getString(PatchouliGuideAdapter.NBT_BOOK_KEY);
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
        assertEquals(TestFixtures.customData(retained), TestFixtures.customData(opener));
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
                TestFixtures.customData(opener).getString(PatchouliGuideAdapter.NBT_BOOK_KEY));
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

    @Test
    void bookIdThatCoincidesWithAnItemIdIsNeverResolvedAsAnItem() {
        BookKey coincidence = new BookKey(PatchouliGuideAdapter.SYSTEM_ID,
                ResourceLocation.fromNamespaceAndPath("minecraft", "book"));

        Optional<ItemStack> opener = PatchouliGuideAdapter.resolveNativeOpener(
                coincidence, ItemStack.EMPTY, stack -> Optional.empty(),
                canonical(ItemStack.EMPTY), IS_GENERIC);

        assertTrue(opener.isEmpty(), "a book id must never be looked up in the item registry");
    }

    @Test
    void legacyCustomDataPatchouliBookKeyIsStillIdentified() {
        PatchouliGuideAdapter adapter = new PatchouliGuideAdapter();
        ItemStack legacy = tagged(KEY);
        assertEquals(Optional.of(KEY), adapter.identify(legacy));
    }
}
