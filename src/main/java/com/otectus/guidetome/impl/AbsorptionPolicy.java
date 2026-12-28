package com.otectus.guidetome.impl;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.GuideTomeConfig;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.IGuideTomeData;
import com.otectus.guidetome.api.UnlockResult;
import com.otectus.guidetome.integration.ModTags;
import com.otectus.guidetome.item.ModDataComponents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Global, adapter-independent safety gate for items that must never be absorbed. */
public final class AbsorptionPolicy {

    /**
     * Persistent marker key placed on a book explicitly extracted by its owner.
     *
     * <p>In 1.21.1 this is stored as the native {@link ModDataComponents#EXTRACTED} component
     * ({@code guidetome:extracted}). Legacy {@code DataComponents.CUSTOM_DATA} entries bearing the
     * 1.20.1 boolean key {@code "guidetome:extracted"} are also recognized and cleaned on clear so
     * migrated stacks behave seamlessly.
     */
    public static final String EXTRACTED_MARKER = "guidetome:extracted";

    private static volatile Set<ResourceLocation> exclusionItems =
            parseItems(GuideTomeConfig.DEFAULT_ABSORB_EXCLUSION_ITEMS);
    private static volatile Set<String> exclusionNamespaces =
            parseNamespaces(GuideTomeConfig.DEFAULT_ABSORB_EXCLUSION_MODS);

    private AbsorptionPolicy() {}

    public enum Reason {
        NOT_EXCLUDED,
        EXTRACTED,
        VIRTUAL,
        GLOBAL_ITEM,
        GLOBAL_NAMESPACE,
        FUNCTIONAL_ITEM,
        BLOCKLIST_TAG
    }

    public record Decision(boolean excluded, Reason reason) {
        public static final Decision ALLOWED = new Decision(false, Reason.NOT_EXCLUDED);

        public boolean allowed() {
            return !excluded;
        }
    }

    public static Decision evaluate(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Decision.ALLOWED;
        if (isExtracted(stack)) return new Decision(true, Reason.EXTRACTED);
        if (UseSimulator.isVirtual(stack)) return new Decision(true, Reason.VIRTUAL);

        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id != null) {
            // Classify known Apotheosis / Apothic Enchanting tomes as FUNCTIONAL_ITEM ahead of
            // GLOBAL_ITEM so legacy retained tomes remain recoverable via /guidetome recover.
            if (FunctionalItemDetector.isKnownApotheosisTome(id)) {
                return new Decision(true, Reason.FUNCTIONAL_ITEM);
            }
            if (exclusionItems.contains(id)) return new Decision(true, Reason.GLOBAL_ITEM);
            if (exclusionNamespaces.contains(id.getNamespace())) {
                return new Decision(true, Reason.GLOBAL_NAMESPACE);
            }
        }
        // Structural safety, ahead of the tag: an item that does something when used is never
        // documentation, however a pack tagged or configured it.
        if (FunctionalItemDetector.evaluate(stack).functional()) {
            return new Decision(true, Reason.FUNCTIONAL_ITEM);
        }
        if (stack.is(ModTags.Items.ABSORB_BLOCKLIST)) {
            return new Decision(true, Reason.BLOCKLIST_TAG);
        }
        return Decision.ALLOWED;
    }

    public static boolean isExcluded(ItemStack stack) {
        return evaluate(stack).excluded();
    }

    /**
     * The exclusion gate for a <em>deliberate</em> player action -- crafting a book into the tome
     * or sneak-reabsorbing it. Identical to {@link #isExcluded} except that an extraction marker
     * does not exclude.
     */
    public static boolean isExcludedForExplicitAction(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Decision decision = evaluate(stack);
        if (!decision.excluded()) return false;
        if (decision.reason() != Reason.EXTRACTED) return true;
        // Re-evaluate an unmarked copy so a stack that is both extracted and hard-excluded still
        // gets rejected for its underlying hard exclusion or functional-item signal.
        ItemStack unmarked = stack.copy();
        clearExtracted(unmarked);
        return evaluate(unmarked).excluded();
    }

    /**
     * How many items to consume from a source stack after an unlock attempt — the single decision
     * every absorption site must agree on.
     */
    public static int consumptionFor(UnlockResult result, int available, boolean wholeStack) {
        if (available <= 0) return 0;
        return result == UnlockResult.ADDED ? 1 : 0;
    }

    /** Convenience overload for the always-conserving policy. */
    public static int consumptionFor(UnlockResult result, int available) {
        return consumptionFor(result, available, false);
    }

    /**
     * Clears the extraction exemption from a stack (both native component and legacy custom_data),
     * leaving no empty {@link DataComponents#CUSTOM_DATA} behind.
     *
     * @return true if the stack carried the marker and it was removed.
     */
    public static boolean clearExtracted(ItemStack stack) {
        if (!isExtracted(stack)) return false;
        if (ModDataComponents.EXTRACTED.isBound()) {
            stack.remove(ModDataComponents.EXTRACTED.get());
        }
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null && customData.contains(EXTRACTED_MARKER)) {
            CompoundTag copy = customData.copyTag();
            copy.remove(EXTRACTED_MARKER);
            if (copy.isEmpty()) {
                stack.remove(DataComponents.CUSTOM_DATA);
            } else {
                stack.set(DataComponents.CUSTOM_DATA, CustomData.of(copy));
            }
        }
        return true;
    }

    public static boolean isExtracted(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (ModDataComponents.EXTRACTED.isBound() && stack.has(ModDataComponents.EXTRACTED.get())) {
            return true;
        }
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        return customData != null && customData.copyTag().getBoolean(EXTRACTED_MARKER);
    }

    public static void markExtracted(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        if (ModDataComponents.EXTRACTED.isBound()) {
            stack.set(ModDataComponents.EXTRACTED.get(), Unit.INSTANCE);
        } else {
            // Fallback only for plain non-NeoForge unit test JVMs where DeferredRegister isn't bound.
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean(EXTRACTED_MARKER, true));
        }
    }

    public static boolean isExcludedId(ResourceLocation id) {
        return id != null && (exclusionItems.contains(id)
                || exclusionNamespaces.contains(id.getNamespace()));
    }

    /** One matched library entry and why it matched, so a purge can explain itself before acting. */
    public record ExcludedEntry(BookKey key, Reason reason) {}

    public static List<ExcludedEntry> findExcluded(IGuideTomeData data) {
        List<ExcludedEntry> result = new ArrayList<>();
        for (BookKey key : data.getBooks()) {
            if (FunctionalItemDetector.isKnownApotheosisTome(key.bookId())) {
                result.add(new ExcludedEntry(key, Reason.FUNCTIONAL_ITEM));
                continue;
            }
            if (exclusionItems.contains(key.bookId())) {
                result.add(new ExcludedEntry(key, Reason.GLOBAL_ITEM));
                continue;
            }
            if (exclusionNamespaces.contains(key.bookId().getNamespace())) {
                result.add(new ExcludedEntry(key, Reason.GLOBAL_NAMESPACE));
                continue;
            }
            ItemStack retained = data.getBookStack(key);
            if (retained.isEmpty()) continue;
            Decision decision = evaluate(retained);
            if (decision.excluded() && decision.reason() != Reason.EXTRACTED
                    && decision.reason() != Reason.VIRTUAL) {
                result.add(new ExcludedEntry(key, decision.reason()));
            }
        }
        return result;
    }

    public static boolean isRecoverable(IGuideTomeData data, ExcludedEntry entry) {
        if (data == null || entry == null) return false;
        if (entry.reason() != Reason.FUNCTIONAL_ITEM) return false;
        return !data.getBookStack(entry.key()).isEmpty();
    }

    public static int purgeExcluded(IGuideTomeData data) {
        return purge(data, findExcluded(data));
    }

    public static int purge(IGuideTomeData data, List<ExcludedEntry> entries) {
        int removed = 0;
        for (ExcludedEntry entry : entries) {
            if (data.lockBook(entry.key())) removed++;
        }
        return removed;
    }

    public static void rebuild(Collection<? extends String> items,
                               Collection<? extends String> namespaces) {
        Set<ResourceLocation> rebuiltItems = new HashSet<>(
                parseItems(GuideTomeConfig.DEFAULT_ABSORB_EXCLUSION_ITEMS));
        rebuiltItems.addAll(parseItems(items));
        exclusionItems = Set.copyOf(rebuiltItems);

        Set<String> rebuiltNamespaces = new HashSet<>(
                parseNamespaces(GuideTomeConfig.DEFAULT_ABSORB_EXCLUSION_MODS));
        rebuiltNamespaces.addAll(parseNamespaces(namespaces));
        exclusionNamespaces = Set.copyOf(rebuiltNamespaces);
        GuideTome.LOGGER.info(
                "Guide Tome: absorption policy active ({} item(s) + {} namespace(s) globally excluded)",
                exclusionItems.size(), exclusionNamespaces.size());
    }

    public static void rebuildFromConfig() {
        if (GuideTomeConfig.COMMON_SPEC.isLoaded()) {
            rebuild(GuideTomeConfig.COMMON.absorbExclusionItems.get(),
                    GuideTomeConfig.COMMON.absorbExclusionMods.get());
        } else {
            rebuild(GuideTomeConfig.DEFAULT_ABSORB_EXCLUSION_ITEMS,
                    GuideTomeConfig.DEFAULT_ABSORB_EXCLUSION_MODS);
        }
    }

    private static Set<ResourceLocation> parseItems(Collection<? extends String> values) {
        Set<ResourceLocation> parsed = new HashSet<>();
        if (values != null) {
            for (String raw : values) {
                ResourceLocation id = raw == null ? null : ResourceLocation.tryParse(raw);
                if (id == null) {
                    GuideTome.LOGGER.warn("absorbExclusionItems: invalid item id '{}', skipping", raw);
                } else {
                    parsed.add(id);
                }
            }
        }
        return Set.copyOf(parsed);
    }

    private static Set<String> parseNamespaces(Collection<? extends String> values) {
        Set<String> parsed = new HashSet<>();
        if (values != null) {
            for (String raw : values) {
                if (raw == null || raw.isBlank() || ResourceLocation.tryBuild(raw, "check") == null) {
                    GuideTome.LOGGER.warn("absorbExclusionMods: invalid namespace '{}', skipping", raw);
                } else {
                    parsed.add(raw);
                }
            }
        }
        return Set.copyOf(parsed);
    }
}
