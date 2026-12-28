package com.otectus.guidetome;

import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.capability.GuideTomeData;
import com.otectus.guidetome.impl.AbsorptionPolicy;
import com.otectus.guidetome.impl.BookExtraction;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookExtractionTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void materializeReturnsOneDefensiveCopyWithOriginalData() {
        GuideTomeData data = new GuideTomeData();
        BookKey key = new BookKey(ResourceLocation.fromNamespaceAndPath("guidetome", "test"),
                ResourceLocation.fromNamespaceAndPath("minecraft", "written_book"));
        ItemStack source = new ItemStack(Items.WRITTEN_BOOK, 5);
        TestFixtures.putCustomData(source, tag -> tag.putInt("stored_xp", 345));
        data.unlockBook(key, source);

        ItemStack extracted = BookExtraction.materialize(data, key);
        AbsorptionPolicy.markExtracted(extracted);

        assertEquals(1, extracted.getCount());
        assertEquals(345, TestFixtures.customData(extracted).getInt("stored_xp"));
        assertTrue(AbsorptionPolicy.isExtracted(extracted));
        assertFalse(AbsorptionPolicy.isExtracted(data.getBookStack(key)),
                "marking the returned copy must not mutate retained capability data");
    }
}
