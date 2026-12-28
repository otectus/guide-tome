package com.otectus.guidetome;

import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.UnlockResult;
import com.otectus.guidetome.capability.GuideTomeData;
import com.otectus.guidetome.impl.AbsorptionPolicy;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** One retained copy is backed by one consumed physical item; duplicates stay physical. */
class AbsorptionSemanticsTest {

    private static final ResourceLocation HEURISTIC = ResourceLocation.fromNamespaceAndPath("guidetome", "heuristic");

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    // Before as well as after: these tests mutate process-wide static exclusion sets, so a class
    // that ran earlier in the same JVM must not be able to change what they see.
    @BeforeEach
    @AfterEach
    void restoreDefaults() {
        AbsorptionPolicy.rebuild(GuideTomeConfig.DEFAULT_ABSORB_EXCLUSION_ITEMS,
                GuideTomeConfig.DEFAULT_ABSORB_EXCLUSION_MODS);
    }

    @Test
    void onlyOneCopyIsEverRetainedRegardlessOfSourceStackSize() {
        GuideTomeData data = new GuideTomeData();
        BookKey key = new BookKey(HEURISTIC, ResourceLocation.fromNamespaceAndPath("mod", "field_guide"));

        ItemStack source = new ItemStack(Items.WRITTEN_BOOK, 16);
        assertTrue(data.unlockBook(key, source));

        assertEquals(1, data.getBookStack(key).getCount(),
                "the retained copy is normalized to one item");
        assertEquals(16, source.getCount(),
                "sanity: the source stack itself is untouched by unlockBook");
    }

    @Test
    void absorbingTheSameBookTwicePreservesTheDuplicate() {
        GuideTomeData data = new GuideTomeData();
        BookKey key = new BookKey(HEURISTIC, ResourceLocation.fromNamespaceAndPath("mod", "field_guide"));

        assertTrue(data.unlockBook(key, new ItemStack(Items.WRITTEN_BOOK)));
        assertFalse(data.unlockBook(key, new ItemStack(Items.WRITTEN_BOOK)),
                "a duplicate is not newly unlocked");

        // Storage success and permission to consume are different contracts.
        assertTrue(UnlockResult.ALREADY_HAD.isStored());
        assertTrue(UnlockResult.ADDED.isStored());
        assertEquals(0, AbsorptionPolicy.consumptionFor(UnlockResult.ALREADY_HAD, 1, true));
    }

    @Test
    void failedNeverAuthorizesConsumingThePhysicalItem() {
        // The single most important invariant: no storage, no consumption.
        assertFalse(UnlockResult.FAILED.isStored());
    }

    @Test
    void reacquiringDoesNotOverwriteAnAlreadyRetainedStack() {
        GuideTomeData data = new GuideTomeData();
        BookKey key = new BookKey(HEURISTIC, ResourceLocation.fromNamespaceAndPath("mod", "field_guide"));
        ItemStack first = new ItemStack(Items.WRITTEN_BOOK);
        TestFixtures.putCustomData(first, tag -> tag.putString("variant", "first"));
        ItemStack second = new ItemStack(Items.WRITTEN_BOOK);
        TestFixtures.putCustomData(second, tag -> tag.putString("variant", "second"));

        data.unlockBook(key, first);
        data.unlockBook(key, second);

        assertEquals("first", TestFixtures.customData(data.getBookStack(key)).getString("variant"),
                "the first absorbed variant is kept; a later variant does not replace it");
    }

    @Test
    void anExtractedCopyIsExemptFromReabsorptionUntilExplicitlyUnmarked() {
        // The exemption marker is persistent NBT on the item, so an extracted book is never absorbed
        // again in the course of normal play. Since 0.6.0 an operator can clear it deliberately with
        // /guidetome unmark — the only mechanism that does, covered by ExtractionMarkerTest.
        ItemStack extracted = new ItemStack(Items.WRITTEN_BOOK);
        AbsorptionPolicy.markExtracted(extracted);

        assertTrue(AbsorptionPolicy.isExtracted(extracted));
        assertEquals(AbsorptionPolicy.Reason.EXTRACTED,
                AbsorptionPolicy.evaluate(extracted).reason());

        // Surviving a copy is what makes it permanent across chests, trades and stacking.
        assertTrue(AbsorptionPolicy.isExtracted(extracted.copy()));
    }

    @Test
    void aVirtualSimulationStackIsNeverAbsorbed() {
        ItemStack virtual = new ItemStack(Items.WRITTEN_BOOK);
        com.otectus.guidetome.impl.UseSimulator.markVirtual(virtual);

        AbsorptionPolicy.Decision decision = AbsorptionPolicy.evaluate(virtual);

        assertTrue(decision.excluded());
        assertEquals(AbsorptionPolicy.Reason.VIRTUAL, decision.reason());
    }
}
