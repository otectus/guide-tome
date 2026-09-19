package com.otectus.guidetome;

import com.otectus.guidetome.api.UnlockResult;
import com.otectus.guidetome.impl.AbsorptionPolicy;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Shared consumption contract; actual recipe remainders are covered by Forge GameTests. */
class CraftingRefundTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** Vanilla is about to take one ingredient; a remainder is required unless stored newly. */
    private static boolean refunds(UnlockResult result, boolean wholeStack) {
        return AbsorptionPolicy.consumptionFor(result, 1, wholeStack) <= 0;
    }

    @Test
    void aStoredBookIsConsumedInEitherStackMode() {
        assertFalse(refunds(UnlockResult.ADDED, true));
        assertFalse(refunds(UnlockResult.ADDED, false));
    }

    @Test
    void aFailedStoreAlwaysRefunds() {
        // The invariant every absorption site holds: no storage, no consumption. Vanilla will still
        // shrink the slot, so without the refund this craft would destroy the book outright.
        assertTrue(refunds(UnlockResult.FAILED, true));
        assertTrue(refunds(UnlockResult.FAILED, false));
    }

    @Test
    void aNullResultRefunds() {
        // A defensive caller must never be read as "safe to destroy".
        assertTrue(refunds(null, true));
        assertTrue(refunds(null, false));
    }

    @Test
    void aDuplicateIsReturnedDespiteALegacyWholeStackSetting() {
        assertTrue(refunds(UnlockResult.ALREADY_HAD, true));
        assertTrue(refunds(UnlockResult.ALREADY_HAD, false));
    }

    @Test
    void aRefundIsAlwaysExactlyOneItem() {
        // The handler refunds a single item because vanilla takes a single item. Larger slots are
        // untouched by this path: a slot of five loses one per craft, as any recipe would.
        for (int available : new int[] {1, 2, 5, 64}) {
            assertEquals(0, AbsorptionPolicy.consumptionFor(UnlockResult.FAILED, available, true));
            assertEquals(0, AbsorptionPolicy.consumptionFor(UnlockResult.FAILED, available, false));
        }
    }
}
