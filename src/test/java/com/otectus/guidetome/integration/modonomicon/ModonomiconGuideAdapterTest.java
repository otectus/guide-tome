package com.otectus.guidetome.integration.modonomicon;

import com.otectus.guidetome.api.BookKey;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModonomiconGuideAdapterTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void distinctModonomiconBookIdsProduceDistinctKeysAndBlankStacksAreIgnored() {
        ModonomiconGuideAdapter adapter = new ModonomiconGuideAdapter();

        ItemStack blank = new ItemStack(Items.BOOK);
        assertTrue(adapter.identify(blank).isEmpty(), "blank stack without modonomicon:book_id must not match");

        ItemStack occ = new ItemStack(Items.BOOK);
        occ.getOrCreateTag().putString(ModonomiconGuideAdapter.NBT_BOOK_ID_KEY, "occultism:dictionary_of_spirits");

        ItemStack demo = new ItemStack(Items.BOOK);
        demo.getOrCreateTag().putString(ModonomiconGuideAdapter.NBT_BOOK_ID_KEY, "modonomicon:demo");

        BookKey occKey = adapter.identify(occ).orElseThrow();
        BookKey demoKey = adapter.identify(demo).orElseThrow();
        assertEquals(ModonomiconGuideAdapter.SYSTEM_ID, occKey.systemId());
        assertEquals(new ResourceLocation("occultism", "dictionary_of_spirits"), occKey.bookId());
        assertNotEquals(occKey, demoKey);
    }

    @Test
    void customSubclassStampingBookIdInDefaultInstanceMatchesFreshCraftedStack() {
        // Freshly crafted stacks have no NBT until opened, yet must resolve to the same book id
        // as an already-opened copy carrying the tag via the item's default instance.
        ItemStack crafted = new ItemStack(Items.BOOK);
        ItemStack defaultInstance = new ItemStack(Items.BOOK);
        defaultInstance.getOrCreateTag().putString(
                ModonomiconGuideAdapter.NBT_BOOK_ID_KEY, "occultism:dictionary_of_spirits");

        ResourceLocation fromCrafted = ModonomiconGuideAdapter.readBookId(crafted, () -> defaultInstance);
        ResourceLocation fromOpened = ModonomiconGuideAdapter.readBookId(defaultInstance, () -> defaultInstance);
        assertEquals(new ResourceLocation("occultism", "dictionary_of_spirits"), fromCrafted);
        assertEquals(fromOpened, fromCrafted);

        // Blank generic template has no book_id on either the stack or its default instance.
        assertEquals(null, ModonomiconGuideAdapter.readBookId(crafted, () -> new ItemStack(Items.BOOK)));
    }
}
