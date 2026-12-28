package com.otectus.guidetome;

import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.impl.AbsorptionPolicy;
import com.otectus.guidetome.integration.VanillaBookAdapter;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The vanilla book family shares five item ids across an unbounded number of distinct books, so the
 * key carries a canonical component digest. These tests pin the two properties that matter:
 * distinct books get distinct keys, and the same book always gets the <em>same</em> key.
 */
class VanillaBookKeyTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ItemStack writtenBook(String title, String author, String... pages) {
        return TestFixtures.writtenBook(title, author, pages);
    }

    private static BookKey keyOf(ItemStack stack) {
        Optional<BookKey> key = VanillaBookAdapter.keyFor(stack);
        assertTrue(key.isPresent(), "expected a vanilla book key for " + stack);
        return key.get();
    }

    @Test
    void plainBookGetsABareStableKey() {
        BookKey key = keyOf(new ItemStack(Items.BOOK));
        assertEquals(VanillaBookAdapter.SYSTEM_ID, key.systemId());
        assertEquals(ResourceLocation.fromNamespaceAndPath("minecraft", "book"), key.bookId());
    }

    @Test
    void writtenBooksWithDifferentTitlesGetDifferentKeys() {
        assertNotEquals(keyOf(writtenBook("Volume I", "Ada", "one")).bookId(),
                keyOf(writtenBook("Volume II", "Ada", "one")).bookId());
    }

    @Test
    void writtenBooksWithDifferentContentGetDifferentKeys() {
        assertNotEquals(keyOf(writtenBook("Notes", "Ada", "first")).bookId(),
                keyOf(writtenBook("Notes", "Ada", "second")).bookId());
    }

    @Test
    void writableBooksWithDifferentPagesGetDifferentKeys() {
        ItemStack a = new ItemStack(Items.WRITABLE_BOOK);
        a.set(DataComponents.WRITABLE_BOOK_CONTENT,
                new WritableBookContent(List.of(Filterable.passThrough("draft one"))));
        ItemStack b = new ItemStack(Items.WRITABLE_BOOK);
        b.set(DataComponents.WRITABLE_BOOK_CONTENT,
                new WritableBookContent(List.of(Filterable.passThrough("draft two"))));
        assertNotEquals(keyOf(a).bookId(), keyOf(b).bookId());
    }

    @Test
    void identicalBooksGetIdenticalKeys() {
        assertEquals(keyOf(writtenBook("Notes", "Ada", "a", "b")).bookId(),
                keyOf(writtenBook("Notes", "Ada", "a", "b")).bookId());
    }

    @Test
    void keyIsIndependentOfCustomDataInsertionOrder() {
        ItemStack forwards = new ItemStack(Items.WRITTEN_BOOK);
        TestFixtures.putCustomData(forwards, a -> {
            a.putString("author", "Ada");
            a.putString("title", "Notes");
            a.putInt("generation", 0);
        });

        ItemStack backwards = new ItemStack(Items.WRITTEN_BOOK);
        TestFixtures.putCustomData(backwards, b -> {
            b.putInt("generation", 0);
            b.putString("title", "Notes");
            b.putString("author", "Ada");
        });

        assertEquals(keyOf(forwards).bookId(), keyOf(backwards).bookId());
    }

    @Test
    void extractionMarkerDoesNotChangeTheKey() {
        ItemStack plain = writtenBook("Notes", "Ada", "a");
        ItemStack marked = writtenBook("Notes", "Ada", "a");
        AbsorptionPolicy.markExtracted(marked);
        assertTrue(AbsorptionPolicy.isExtracted(marked));
        assertEquals(keyOf(plain).bookId(), keyOf(marked).bookId());
    }

    @Test
    void enchantedBooksWithDifferentEnchantmentsGetDifferentKeys() {
        ItemStack mending = EnchantedBookItem.createForEnchantment(
                new EnchantmentInstance(TestFixtures.enchantment(Enchantments.MENDING), 1));
        ItemStack sharpness = EnchantedBookItem.createForEnchantment(
                new EnchantmentInstance(TestFixtures.enchantment(Enchantments.SHARPNESS), 5));

        assertNotEquals(keyOf(mending).bookId(), keyOf(sharpness).bookId());
    }

    @Test
    void enchantedBooksWithDifferentLevelsGetDifferentKeys() {
        ItemStack one = EnchantedBookItem.createForEnchantment(
                new EnchantmentInstance(TestFixtures.enchantment(Enchantments.SHARPNESS), 1));
        ItemStack five = EnchantedBookItem.createForEnchantment(
                new EnchantmentInstance(TestFixtures.enchantment(Enchantments.SHARPNESS), 5));

        assertNotEquals(keyOf(one).bookId(), keyOf(five).bookId());
    }

    @Test
    void everyGeneratedBookIdIsAValidResourceLocation() {
        for (ItemStack stack : new ItemStack[] {
                new ItemStack(Items.BOOK),
                new ItemStack(Items.WRITABLE_BOOK),
                writtenBook("A Very Long Title: With Punctuation!", "Ada", "page"),
                new ItemStack(Items.KNOWLEDGE_BOOK),
        }) {
            ResourceLocation id = keyOf(stack).bookId();
            assertNotNull(ResourceLocation.tryParse(id.toString()), "invalid id " + id);
        }
    }

    @Test
    void baseItemIdStripsTheDigest() {
        BookKey key = keyOf(writtenBook("Notes", "Ada", "a"));
        assertEquals(ResourceLocation.fromNamespaceAndPath("minecraft", "written_book"),
                VanillaBookAdapter.baseItemId(key));
        assertEquals(ResourceLocation.fromNamespaceAndPath("minecraft", "book"),
                VanillaBookAdapter.baseItemId(keyOf(new ItemStack(Items.BOOK))));
    }

    @Test
    void nonBookItemsAreNotClaimed() {
        assertTrue(VanillaBookAdapter.keyFor(new ItemStack(Items.STICK)).isEmpty());
        assertTrue(VanillaBookAdapter.keyFor(ItemStack.EMPTY).isEmpty());
        assertTrue(VanillaBookAdapter.keyFor(null).isEmpty());
    }

    @Test
    void theAdapterNeverClaimsAStackAmbiently() {
        VanillaBookAdapter adapter = new VanillaBookAdapter();
        assertTrue(adapter.identify(new ItemStack(Items.ENCHANTED_BOOK)).isEmpty());
        assertTrue(adapter.identify(writtenBook("Notes", "Ada", "a")).isEmpty());
        assertTrue(adapter.identify(new ItemStack(Items.BOOK)).isEmpty());
    }

    @Test
    void displayNamePrefersTheRetainedStack() {
        ItemStack stack = writtenBook("The Wandering Trader", "Ada", "a");
        BookKey key = keyOf(stack);
        assertEquals(stack.getHoverName().getString(),
                new VanillaBookAdapter().displayName(key, stack).getString());
        assertEquals("The Wandering Trader", stack.getHoverName().getString());
    }
}
