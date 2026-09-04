package com.otectus.guidetome.impl;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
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
 * The structural half of the absorption safety net. The interesting cases are the negatives: real
 * guides carry NBT and vanilla's enchanted book carries enchantment data, so neither may register as
 * functional.
 */
class FunctionalItemDetectorTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** The probe list is process-wide; leave it as it was found. */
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
        stack.enchant(Enchantments.UNBREAKING, 1);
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
        ItemStack stack = new ItemStack(Items.WRITTEN_BOOK);
        ListTag pages = new ListTag();
        pages.add(StringTag.valueOf("{\"text\":\"hello\"}"));
        stack.getOrCreateTag().put("pages", pages);
        assertFalse(FunctionalItemDetector.evaluate(stack).functional(),
                "state is normal for documentation and must not be a functional signal");
    }

    @Test
    void aPatchouliBookTagIsNotFunctional() {
        ItemStack stack = new ItemStack(Items.BOOK);
        stack.getOrCreateTag().putString("patchouli:book", "botania:lexicon");
        assertFalse(FunctionalItemDetector.evaluate(stack).functional());
    }

    @Test
    void anEnchantedBookIsNotFunctional() {
        // StoredEnchantments, not Enchantments: isEnchanted() must not see it, or every vanilla
        // enchanted book would be refused.
        ItemStack stack = EnchantedBookItem.createForEnchantment(
                new EnchantmentInstance(Enchantments.UNBREAKING, 1));
        assertEquals(FunctionalItemDetector.Reason.NONE,
                FunctionalItemDetector.evaluate(stack).reason());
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
        // Must fail open here: a broken third-party probe cannot be allowed to abort a pickup.
        assertEquals(FunctionalItemDetector.Reason.NONE,
                FunctionalItemDetector.evaluate(new ItemStack(Items.PAPER)).reason());
    }

    @Test
    void functionalPathMarkerIsAdvisoryAndSubstringBased() {
        assertEquals(Optional.of("scroll"), FunctionalItemDetector.functionalPathMarker(
                new ResourceLocation("somemod", "knowledge_scroll")));
        assertTrue(FunctionalItemDetector.functionalPathMarker(
                new ResourceLocation("minecraft", "book")).isEmpty());
    }
}
