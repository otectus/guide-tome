package com.otectus.guidetome.impl;

import com.otectus.guidetome.api.IGuideTomeData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.Predicate;

/**
 * Hands an excluded library entry back to its owner instead of destroying it.
 *
 * <p>{@link AbsorptionPolicy#purge} is the destructive answer to "this entry should never have been
 * absorbed"; it is correct when an operator or a pack decided the item must leave play. It is the
 * wrong answer for a save that absorbed a functional book under older rules — the item is still a
 * perfectly good item, and the player paid for it.
 *
 * <p>The entry is removed <em>only</em> after delivery succeeds. A failed hand-off leaves the
 * library untouched so the operator can retry rather than having silently destroyed the item, which
 * is the same never-destroy contract {@link ItemDelivery} states.
 */
public final class ExcludedRecovery {

    private ExcludedRecovery() {}

    /**
     * @param recovered       entries delivered to the player and removed from the library.
     * @param deliveryFailed  entries whose item could not be delivered; still in the library.
     * @param noRetainedStack legacy key-only entries with nothing to give back; purge is their fix.
     */
    public record Result(int recovered, int deliveryFailed, int noRetainedStack) {}

    /**
     * Pure core: delivery is injected so the decision can be tested without a server.
     *
     * <p>The delivered copy carries the extraction marker, exactly as a hand extraction does —
     * without it the next inventory sweep would absorb the item straight back and the recovery
     * would look like it silently did nothing.
     */
    public static Result recover(IGuideTomeData data,
                                 List<AbsorptionPolicy.ExcludedEntry> entries,
                                 Predicate<ItemStack> deliver) {
        int recovered = 0;
        int deliveryFailed = 0;
        int noRetainedStack = 0;
        for (AbsorptionPolicy.ExcludedEntry entry : entries) {
            ItemStack retained = data.getBookStack(entry.key());
            if (retained.isEmpty()) {
                noRetainedStack++;
                continue;
            }
            ItemStack copy = retained.copy();
            AbsorptionPolicy.markExtracted(copy);
            if (deliver.test(copy)) {
                data.lockBook(entry.key());
                recovered++;
            } else {
                deliveryFailed++;
            }
        }
        return new Result(recovered, deliveryFailed, noRetainedStack);
    }

    /** {@link #recover(IGuideTomeData, List, Predicate)} delivering to a real player. */
    public static Result recover(ServerPlayer player, IGuideTomeData data,
                                 List<AbsorptionPolicy.ExcludedEntry> entries) {
        return recover(data, entries, stack -> ItemDelivery.deliver(player, stack));
    }
}
