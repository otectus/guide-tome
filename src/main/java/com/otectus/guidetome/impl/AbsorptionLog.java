package com.otectus.guidetome.impl;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.GuideTomeConfig;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.UnlockResult;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * One structured line per absorption decision, so a log from a modpack player answers "why was this
 * absorbed / refused" without a second reproduction. Silent unless {@code verboseLogging} is on.
 */
public final class AbsorptionLog {

    private AbsorptionLog() {}

    /** {@link #decision(String, ItemStack, AbsorptionPolicy.Decision, Optional, UnlockResult)} evaluating the policy itself. */
    public static void decision(String channel, ItemStack stack, Optional<BookKey> claim,
                                @Nullable UnlockResult result) {
        if (!verbose()) return;
        decision(channel, stack, AbsorptionPolicy.evaluate(stack), claim, result);
    }

    public static void decision(String channel, ItemStack stack, AbsorptionPolicy.Decision policy,
                                Optional<BookKey> claim, @Nullable UnlockResult result) {
        if (!verbose()) return;
        GuideTome.LOGGER.info(
                "Guide Tome absorption: channel={} item={} policy={} reason={} adapter={} result={}",
                channel, itemId(stack),
                policy != null && policy.excluded() ? "EXCLUDED" : "ALLOWED",
                policy == null ? AbsorptionPolicy.Reason.NOT_EXCLUDED : policy.reason(),
                claim == null ? "none" : claim.map(k -> k.systemId().toString()).orElse("none"),
                result == null ? "-" : result);
    }

    private static boolean verbose() {
        return GuideTomeConfig.COMMON_SPEC.isLoaded() && GuideTomeConfig.COMMON.verboseLogging.get();
    }

    private static String itemId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "empty";
        return String.valueOf(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }
}
