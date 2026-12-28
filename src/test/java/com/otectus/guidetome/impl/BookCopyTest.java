package com.otectus.guidetome.impl;

import com.otectus.guidetome.GuideTomeConfig;
import com.otectus.guidetome.TestFixtures;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.capability.GuideTomeData;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Copying differs from extraction in one critical way: the library entry survives. Every test here
 * pins a consequence of that contract under 1.21.1 data components.
 */
class BookCopyTest {

    private static final BookKey KEY = new BookKey(
            ResourceLocation.fromNamespaceAndPath("guidetome", "test"),
            ResourceLocation.fromNamespaceAndPath("minecraft", "written_book"));

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @AfterEach
    void restorePolicy() {
        AbsorptionPolicy.rebuild(GuideTomeConfig.DEFAULT_ABSORB_EXCLUSION_ITEMS,
                GuideTomeConfig.DEFAULT_ABSORB_EXCLUSION_MODS);
    }

    @Test
    void aNewExclusionPreventsCopyingWithoutDestroyingTheRetainedOriginal() {
        GuideTomeData data = libraryWithOneBook();
        AbsorptionPolicy.rebuild(List.of("minecraft:written_book"), List.of());
        assertTrue(BookCopy.prepareCopy(data, KEY).isEmpty());
        assertTrue(data.hasBook(KEY));
        assertEquals("Field Notes",
                TestFixtures.customData(BookExtraction.materialize(data, KEY)).getString("title"));
    }

    @Test
    void enchantedAndKnowledgeBooksCannotBeCopiedEvenFromLegacyEntries() {
        ItemStack sharp = EnchantedBookItem.createForEnchantment(
                new EnchantmentInstance(TestFixtures.enchantment(Enchantments.SHARPNESS), 5));
        for (ItemStack source : List.of(new ItemStack(Items.KNOWLEDGE_BOOK), sharp)) {
            GuideTomeData data = new GuideTomeData();
            data.unlockBook(KEY, source);
            assertTrue(BookCopy.prepareCopy(data, KEY).isEmpty());
            assertTrue(ItemStack.matches(source, BookExtraction.materialize(data, KEY)),
                    "copy rejection must leave the exact original recoverable");
        }
    }

    @Test
    void storedEnchantmentsAreRejectedOnAnOtherwiseCopyableWrittenBook() {
        ItemStack source = new ItemStack(Items.WRITTEN_BOOK);
        ItemStack enchanted = EnchantedBookItem.createForEnchantment(
                new EnchantmentInstance(TestFixtures.enchantment(Enchantments.MENDING), 1));
        source.set(DataComponents.STORED_ENCHANTMENTS,
                enchanted.get(DataComponents.STORED_ENCHANTMENTS));
        GuideTomeData data = new GuideTomeData();
        data.unlockBook(KEY, source);
        assertTrue(BookCopy.prepareCopy(data, KEY).isEmpty());
        assertTrue(data.hasBook(KEY));
    }

    @Test
    void unrecognizedLegacyItemsCannotBeTurnedIntoRepeatableCopies() {
        GuideTomeData data = new GuideTomeData();
        data.unlockBook(KEY, new ItemStack(Items.DIAMOND));
        assertTrue(BookCopy.prepareCopy(data, KEY).isEmpty());
        assertTrue(BookExtraction.materialize(data, KEY).is(Items.DIAMOND));
    }

    private static GuideTomeData libraryWithOneBook() {
        GuideTomeData data = new GuideTomeData();
        ItemStack source = new ItemStack(Items.WRITTEN_BOOK, 3);
        TestFixtures.putCustomData(source, tag -> tag.putString("title", "Field Notes"));
        data.unlockBook(KEY, source);
        return data;
    }

    @Test
    void copyingLeavesTheLibraryEntryAndItsRetainedStackUntouched() {
        GuideTomeData data = libraryWithOneBook();

        ItemStack copy = BookCopy.prepareCopy(data, KEY);

        assertTrue(data.hasBook(KEY), "copying must not remove the entry the way extraction does");
        ItemStack retained = data.getBookStack(KEY);
        assertFalse(AbsorptionPolicy.isExtracted(retained),
                "marking the copy must not mark the stack still held by the tome");
        assertEquals("Field Notes", TestFixtures.customData(retained).getString("title"));
        assertEquals(1, retained.getCount(), "the retained stack is always normalized to one");

        assertEquals(1, copy.getCount());
        assertEquals("Field Notes", TestFixtures.customData(copy).getString("title"),
                "a copy carries the original's data, not just its item type");
        assertTrue(AbsorptionPolicy.isExtracted(copy),
                "an unmarked copy would be eaten by the next inventory sweep as a known duplicate");
    }

    @Test
    void copyingIsRepeatable() {
        GuideTomeData data = libraryWithOneBook();

        ItemStack first = BookCopy.prepareCopy(data, KEY);
        ItemStack second = BookCopy.prepareCopy(data, KEY);

        assertTrue(ItemStack.isSameItemSameComponents(first, second),
                "furnishing a shelf means clicking copy repeatedly; every click must give the same book");
        assertTrue(data.hasBook(KEY));
    }

    @Test
    void anEntryWithNoMaterializableItemYieldsNothing() {
        GuideTomeData data = new GuideTomeData();
        BookKey unresolvable = new BookKey(
                ResourceLocation.fromNamespaceAndPath("guidetome", "patchouli"),
                ResourceLocation.fromNamespaceAndPath("examplemod", "no_such_thing"));
        data.unlockBook(unresolvable);

        assertTrue(BookCopy.prepareCopy(data, unresolvable).isEmpty(),
                "an empty result is what makes the caller report no_item rather than charging books");
    }

    @Test
    void plainBooksAreCountedAcrossSlotsAndNamedOnesAreNot() {
        Inventory inv = new Inventory(null);
        inv.items.set(0, new ItemStack(Items.BOOK, 5));
        inv.items.set(4, new ItemStack(Items.BOOK, 2));
        ItemStack named = new ItemStack(Items.BOOK, 9);
        TestFixtures.putCustomData(named, tag -> tag.putString("keepsake", "yes"));
        inv.items.set(7, named);

        assertEquals(7, BookCopy.countPlainBooks(inv),
                "a player's component-bearing book must not be spendable as a copy cost");
    }

    @Test
    void chargingSpansSlotsAndReturnsExactlyWhatItTook() {
        Inventory inv = new Inventory(null);
        inv.items.set(0, new ItemStack(Items.BOOK, 2));
        inv.items.set(3, new ItemStack(Items.BOOK, 6));

        List<ItemStack> taken = BookCopy.takePlainBooks(inv, 5);

        int totalTaken = taken.stream().mapToInt(ItemStack::getCount).sum();
        assertEquals(5, totalTaken, "the refund path hands these straight back, so it must be exact");
        assertEquals(3, BookCopy.countPlainBooks(inv));
    }

    @Test
    void chargingNothingTakesNothing() {
        Inventory inv = new Inventory(null);
        inv.items.set(0, new ItemStack(Items.BOOK, 4));

        assertTrue(BookCopy.takePlainBooks(inv, 0).isEmpty(),
                "bookCopyCost = 0 and creative mode both route through here");
        assertEquals(4, BookCopy.countPlainBooks(inv));
    }
}
