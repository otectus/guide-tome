package com.otectus.guidetome;

import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.capability.GuideTomeData;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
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
import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuideTomeDataTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static BookKey patchouli(String mod, String book) {
        return new BookKey(
                ResourceLocation.fromNamespaceAndPath("guidetome", "patchouli"),
                ResourceLocation.fromNamespaceAndPath(mod, book));
    }

    @Test
    void unlockIsIdempotent() {
        GuideTomeData data = new GuideTomeData();
        BookKey key = patchouli("botania", "lexicon");
        assertTrue(data.unlockBook(key));
        assertFalse(data.unlockBook(key));
        assertTrue(data.hasBook(key));
    }

    @Test
    void lockRemoves() {
        GuideTomeData data = new GuideTomeData();
        BookKey key = patchouli("ars_nouveau", "notebook");
        data.unlockBook(key);
        assertTrue(data.lockBook(key));
        assertFalse(data.hasBook(key));
        assertFalse(data.lockBook(key));
    }

    @Test
    void serializationRoundTripPreservesOrder() {
        GuideTomeData data = new GuideTomeData();
        List<BookKey> expected = List.of(
                patchouli("botania", "lexicon"),
                patchouli("ars_nouveau", "notebook"),
                patchouli("create", "encyclopedia"));
        expected.forEach(data::unlockBook);
        data.setReceivedTome(true);

        CompoundTag tag = data.serializeNBT(TestFixtures.registries());

        GuideTomeData copy = new GuideTomeData();
        copy.deserializeNBT(TestFixtures.registries(), tag);

        assertTrue(copy.hasReceivedTome());
        assertIterableEquals(expected, new ArrayList<>(copy.getBooks()));
    }

    @Test
    void retainedStackComponentsSurviveRoundTrip() {
        GuideTomeData data = new GuideTomeData();
        BookKey key = patchouli("example", "stateful_guide");
        ItemStack source = new ItemStack(Items.WRITTEN_BOOK, 4);
        TestFixtures.putCustomData(source, tag -> tag.putString("example:book_id", "chapter_two"));

        assertTrue(data.unlockBook(key, source));
        CompoundTag saved = data.serializeNBT(TestFixtures.registries());

        GuideTomeData copy = new GuideTomeData();
        copy.deserializeNBT(TestFixtures.registries(), saved);
        ItemStack retained = copy.getBookStack(key);

        assertEquals(1, retained.getCount());
        assertEquals(Items.WRITTEN_BOOK, retained.getItem());
        assertEquals("chapter_two", TestFixtures.customData(retained).getString("example:book_id"));
    }

    @Test
    void unavailableModItemStackIsPreservedLosslesslyAcrossSaveReload() {
        BookKey missingModKey = patchouli("absentmod", "codex");
        CompoundTag rawStack = new CompoundTag();
        rawStack.putString("id", "absentmod:codex_item");
        rawStack.putInt("count", 1);
        CompoundTag components = new CompoundTag();
        components.putString("absentmod:chapter", "arcana");
        rawStack.put("components", components);

        CompoundTag entry = missingModKey.toNbt();
        entry.put("stack", rawStack);
        ListTag list = new ListTag();
        list.add(entry);
        CompoundTag saved = new CompoundTag();
        saved.put("books", list);

        GuideTomeData loaded = new GuideTomeData();
        loaded.deserializeNBT(TestFixtures.registries(), saved);

        assertTrue(loaded.hasBook(missingModKey), "entry key must survive while mod is absent");
        assertTrue(loaded.getBookStack(missingModKey).isEmpty(), "absent item cannot instantiate");
        assertTrue(loaded.hasUnparsedStack(missingModKey), "raw stack NBT must be preserved");

        CompoundTag resaved = loaded.serializeNBT(TestFixtures.registries());
        ListTag resavedBooks = resaved.getList("books", net.minecraft.nbt.Tag.TAG_COMPOUND);
        assertEquals(1, resavedBooks.size());
        CompoundTag preservedStack = resavedBooks.getCompound(0).getCompound("stack");
        assertEquals("absentmod:codex_item", preservedStack.getString("id"));
        assertEquals("arcana", preservedStack.getCompound("components").getString("absentmod:chapter"));

        GuideTomeData cloned = new GuideTomeData();
        cloned.copyFrom(loaded);
        assertTrue(cloned.hasUnparsedStack(missingModKey));
    }

    @Test
    void reacquiringLegacyEntryBackfillsMissingStack() {
        GuideTomeData data = new GuideTomeData();
        BookKey key = patchouli("example", "legacy_guide");
        assertTrue(data.unlockBook(key));
        assertTrue(data.getBookStack(key).isEmpty());

        ItemStack replacement = new ItemStack(Items.WRITTEN_BOOK);
        TestFixtures.putCustomData(replacement, tag -> tag.putBoolean("opens", true));
        assertFalse(data.unlockBook(key, replacement));

        assertTrue(TestFixtures.customData(data.getBookStack(key)).getBoolean("opens"));
    }

    @Test
    void deserializeSkipsCorruptEntriesAndKeepsValidOnes() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        // valid
        list.add(patchouli("botania", "lexicon").toNbt());
        // corrupt: unparseable ResourceLocation strings
        CompoundTag bad = new CompoundTag();
        bad.putString("system", "NOT VALID");
        bad.putString("book", "still bad");
        list.add(bad);
        // valid
        list.add(patchouli("create", "encyclopedia").toNbt());
        tag.put("books", list);

        GuideTomeData data = new GuideTomeData();
        data.deserializeNBT(TestFixtures.registries(), tag); // must not throw

        assertEquals(2, data.getBooks().size());
        assertTrue(data.hasBook(patchouli("botania", "lexicon")));
        assertTrue(data.hasBook(patchouli("create", "encyclopedia")));
    }

    @Test
    void deserializeCollapsesDuplicateEntries() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        list.add(patchouli("botania", "lexicon").toNbt());
        list.add(patchouli("botania", "lexicon").toNbt());
        tag.put("books", list);

        GuideTomeData data = new GuideTomeData();
        data.deserializeNBT(TestFixtures.registries(), tag);

        assertEquals(1, data.getBooks().size());
    }

    @Test
    void copyFromReplacesState() {
        GuideTomeData a = new GuideTomeData();
        a.unlockBook(patchouli("botania", "lexicon"));
        a.setReceivedTome(true);

        GuideTomeData b = new GuideTomeData();
        b.unlockBook(patchouli("create", "encyclopedia"));
        b.copyFrom(a);

        assertEquals(1, b.getBooks().size());
        assertTrue(b.hasBook(patchouli("botania", "lexicon")));
        assertFalse(b.hasBook(patchouli("create", "encyclopedia")));
        assertTrue(b.hasReceivedTome());
    }
}
