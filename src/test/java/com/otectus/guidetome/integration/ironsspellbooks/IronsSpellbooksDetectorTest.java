package com.otectus.guidetome.integration.ironsspellbooks;

import com.otectus.guidetome.impl.FunctionalItemDetector;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Iron's own classes cannot be loaded in a unit JVM, so the three reflective checks are injected as
 * predicates — the split that exists for exactly this reason.
 */
class IronsSpellbooksDetectorTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final Predicate<ItemStack> NEVER = s -> false;
    private static final Predicate<ItemStack> ALWAYS = s -> true;

    private static ItemStack stack() {
        return new ItemStack(Items.PAPER);
    }

    @Test
    void scrollWinsOverSpellbookWhenBothMatch() {
        var detector = new IronsSpellbooksDetector(ALWAYS, ALWAYS, ALWAYS);
        assertEquals(FunctionalItemDetector.Reason.IRON_SCROLL,
                detector.classify(stack()).orElseThrow().reason());
    }

    @Test
    void aSpellbookIsReported() {
        var detector = new IronsSpellbooksDetector(NEVER, ALWAYS, NEVER);
        var decision = detector.classify(stack()).orElseThrow();
        assertEquals(FunctionalItemDetector.Reason.IRON_SPELLBOOK, decision.reason());
        assertEquals("minecraft:paper", decision.detail());
    }

    @Test
    void aSpellContainerIsReported() {
        var detector = new IronsSpellbooksDetector(NEVER, NEVER, ALWAYS);
        assertEquals(FunctionalItemDetector.Reason.IRON_SPELL_CONTAINER,
                detector.classify(stack()).orElseThrow().reason());
    }

    @Test
    void nothingMatchingYieldsNoSignal() {
        var detector = new IronsSpellbooksDetector(NEVER, NEVER, NEVER);
        assertTrue(detector.classify(stack()).isEmpty());
    }

    @Test
    void aThrowingCheckIsSwallowedOnEveryCall() {
        Predicate<ItemStack> broken = s -> {
            throw new IllegalStateException("Iron's changed its API");
        };
        var detector = new IronsSpellbooksDetector(broken, NEVER, NEVER);
        // Once warned, still no propagation: an Iron's version bump must not break item pickup.
        assertTrue(detector.classify(stack()).isEmpty());
        assertTrue(detector.classify(stack()).isEmpty());

        var partial = new IronsSpellbooksDetector(broken, ALWAYS, NEVER);
        Optional<FunctionalItemDetector.Decision> decision = partial.classify(stack());
        assertEquals(FunctionalItemDetector.Reason.IRON_SPELLBOOK,
                decision.orElseThrow().reason(),
                "a broken check must disable only itself");
    }
}
