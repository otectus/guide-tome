package com.otectus.guidetome.impl;

import com.otectus.guidetome.TestFixtures;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The structural half of the absorption safety net under 1.21.1 DataComponents.
 */
class FunctionalItemDetectorTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @AfterEach
    void clearProbes() {
        FunctionalItemDetector.clearProbes();
    }

    @Test
    void aToolIsFunctionalBecauseItHasDurability() {
        FunctionalItemDetector.Decision decision =
                FunctionalItemDetector.evaluate(new ItemStack(Items.IRON_SWORD));
        assertTrue(decision.functional());
        assertEquals(FunctionalItemDetector.Reason.DAMAGEABLE, decision.reason());
    }

    @Test
    void aLiveEnchantmentMarksAStackFunctional() {
        ItemStack stack = new ItemStack(Items.BOOK);
        stack.enchant(TestFixtures.enchantment(Enchantments.UNBREAKING), 1);
        assertEquals(FunctionalItemDetector.Reason.ENCHANTED,
                FunctionalItemDetector.evaluate(stack).reason());
    }

    @Test
    void anEdibleItemIsFunctional() {
        assertEquals(FunctionalItemDetector.Reason.KNOWN_CONSUMABLE,
                FunctionalItemDetector.evaluate(new ItemStack(Items.APPLE)).reason());
    }

    @Test
    void aWrittenBookWithPagesIsNotFunctional() {
        ItemStack stack = TestFixtures.writtenBook("Manual", "Ada", "hello");
        assertFalse(FunctionalItemDetector.evaluate(stack).functional(),
                "written book content is documentation and must not be a functional signal");
    }

    @Test
    void aPatchouliBookTagIsNotFunctional() {
        ItemStack stack = new ItemStack(Items.BOOK);
        TestFixtures.putCustomData(stack, tag -> tag.putString("patchouli:book", "botania:lexicon"));
        assertFalse(FunctionalItemDetector.evaluate(stack).functional());
    }

    @Test
    void anEnchantedBookIsNotFunctional() {
        ItemStack stack = EnchantedBookItem.createForEnchantment(
                new EnchantmentInstance(TestFixtures.enchantment(Enchantments.UNBREAKING), 1));
        assertEquals(FunctionalItemDetector.Reason.NONE,
                FunctionalItemDetector.evaluate(stack).reason());
    }

    @Test
    void bothApothicEnchantingAndLegacyApotheosisTomeIdsAreProtected() {
        // 1.21.1 moved enchanting tomes to apothic_enchanting; both namespaces must be guarded.
        assertEquals(24, FunctionalItemDetector.knownApotheosisTomeIds().size());
        assertTrue(FunctionalItemDetector.isKnownApotheosisTome(
                ResourceLocation.fromNamespaceAndPath("apothic_enchanting", "weapon_tome")));
        assertTrue(FunctionalItemDetector.isKnownApotheosisTome(
                ResourceLocation.fromNamespaceAndPath("apothic_enchanting", "scrap_tome")));
        assertTrue(FunctionalItemDetector.isKnownApotheosisTome(
                ResourceLocation.fromNamespaceAndPath("apothic_enchanting", "extraction_tome")));
        assertTrue(FunctionalItemDetector.isKnownApotheosisTome(
                ResourceLocation.fromNamespaceAndPath("apotheosis", "weapon_tome")));
        // Chronicle of Shadows (Patchouli guide) must NOT be in the functional tome set.
        assertFalse(FunctionalItemDetector.isKnownApotheosisTome(
                ResourceLocation.fromNamespaceAndPath("apotheosis", "book")));
    }

    @Test
    void anEmptyStackIsNotFunctional() {
        assertEquals(FunctionalItemDetector.Decision.NONE,
                FunctionalItemDetector.evaluate(ItemStack.EMPTY));
    }

    @Test
    void aRegisteredProbeIsConsultedAndCanBeCleared() {
        FunctionalItemDetector.registerProbe(stack -> stack.is(Items.PAPER)
                ? Optional.of(new FunctionalItemDetector.Decision(
                        true, FunctionalItemDetector.Reason.IRON_SCROLL, "test:scroll"))
                : Optional.empty());

        FunctionalItemDetector.Decision decision =
                FunctionalItemDetector.evaluate(new ItemStack(Items.PAPER));
        assertEquals(FunctionalItemDetector.Reason.IRON_SCROLL, decision.reason());
        assertEquals("test:scroll", decision.detail());

        FunctionalItemDetector.clearProbes();
        assertEquals(FunctionalItemDetector.Reason.NONE,
                FunctionalItemDetector.evaluate(new ItemStack(Items.PAPER)).reason());
    }

    @Test
    void aThrowingProbeIsTreatedAsNoSignal() {
        FunctionalItemDetector.registerProbe(stack -> {
            throw new IllegalStateException("probe is broken");
        });
        assertEquals(FunctionalItemDetector.Reason.NONE,
                FunctionalItemDetector.evaluate(new ItemStack(Items.PAPER)).reason());
    }

    @Test
    void functionalPathMarkerIsAdvisoryAndSubstringBased() {
        assertEquals(Optional.of("scroll"), FunctionalItemDetector.functionalPathMarker(
                ResourceLocation.fromNamespaceAndPath("somemod", "knowledge_scroll")));
        assertTrue(FunctionalItemDetector.functionalPathMarker(
                ResourceLocation.fromNamespaceAndPath("minecraft", "book")).isEmpty());
    }
}
