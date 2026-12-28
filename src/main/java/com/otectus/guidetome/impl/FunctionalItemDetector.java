package com.otectus.guidetome.impl;

import com.otectus.guidetome.GuideTome;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Structural test for "this item does something when you use it" — a spell scroll, a spellbook, a
 * tool — as opposed to documentation the Guide Tome may absorb.
 *
 * <p>On 1.21.1, Apotheosis split its enchanting module into {@code apothic_enchanting}
 * ({@code dev.shadowsoffire.apothic_enchanting.objects.*}). Both the {@code apothic_enchanting} and
 * legacy {@code apotheosis} namespaces and class hierarchies are protected unconditionally.
 */
public final class FunctionalItemDetector {

    private FunctionalItemDetector() {}

    public enum Reason {
        NONE,
        APOTHEOSIS_TOME,
        IRON_SCROLL,
        IRON_SPELLBOOK,
        IRON_SPELL_CONTAINER,
        DAMAGEABLE,
        ENCHANTED,
        KNOWN_CONSUMABLE
    }

    /** One verdict and the evidence for it, so diagnostics can explain a refusal. */
    public record Decision(boolean functional, Reason reason, String detail) {
        public static final Decision NONE = new Decision(false, Reason.NONE, "");
    }

    /** A mod-specific structural check. Empty means "no signal", never "definitely documentation". */
    public interface Probe {
        Optional<Decision> classify(ItemStack stack);
    }

    private static final List<Probe> PROBES = new CopyOnWriteArrayList<>();

    private static final List<String> APOTHEOSIS_TOME_PATHS = List.of(
            "boots_tome",
            "bow_tome",
            "chestplate_tome",
            "helmet_tome",
            "leggings_tome",
            "fishing_tome",
            "other_tome",
            "pickaxe_tome",
            "weapon_tome",
            "scrap_tome",
            "improved_scrap_tome",
            "extraction_tome");

    /**
     * Apotheosis (1.20.1) and Apothic Enchanting (1.21.1) enchanting/scrapping/extraction tomes are
     * gameplay items despite their documentation-like names. Both namespaces are protected so
     * neither current 1.21.1 Apothic Enchanting items nor legacy/addon IDs can ever be absorbed.
     */
    private static final Set<ResourceLocation> KNOWN_APOTHEOSIS_TOMES = buildApotheosisTomeIds();

    private static Set<ResourceLocation> buildApotheosisTomeIds() {
        Set<ResourceLocation> ids = new HashSet<>();
        for (String path : APOTHEOSIS_TOME_PATHS) {
            ids.add(ResourceLocation.fromNamespaceAndPath("apotheosis", path));
            ids.add(ResourceLocation.fromNamespaceAndPath("apothic_enchanting", path));
        }
        return Set.copyOf(ids);
    }

    private static final Set<String> APOTHEOSIS_TOME_CLASSES = Set.of(
            // Apotheosis 1.20.1 / legacy
            "dev.shadowsoffire.apotheosis.ench.objects.TomeItem",
            "dev.shadowsoffire.apotheosis.ench.objects.ScrappingTomeItem",
            "dev.shadowsoffire.apotheosis.ench.objects.ImprovedScrappingTomeItem",
            "dev.shadowsoffire.apotheosis.ench.objects.ExtractionTomeItem",
            // Apothic Enchanting 1.21.1
            "dev.shadowsoffire.apothic_enchanting.objects.TomeItem",
            "dev.shadowsoffire.apothic_enchanting.objects.ScrappingTomeItem",
            "dev.shadowsoffire.apothic_enchanting.objects.ImprovedScrappingTomeItem",
            "dev.shadowsoffire.apothic_enchanting.objects.ExtractionTomeItem");

    /** Path substrings that mark an item as functional gear rather than documentation. */
    public static final List<String> FUNCTIONAL_PATH_MARKERS =
            List.of("spell", "scroll", "caster", "focus", "rune", "wand", "skill",
                    "level", "experience", "xp", "summon", "ability", "upgrade",
                    "necromancer");

    private static final java.util.Map<Probe, AtomicBoolean> PROBE_WARNED =
            new ConcurrentHashMap<>();

    public static void registerProbe(Probe probe) {
        if (probe != null) PROBES.add(probe);
    }

    /** Drops every registered probe. Exists for test isolation; production never calls it. */
    public static void clearProbes() {
        PROBES.clear();
        PROBE_WARNED.clear();
    }

    public static Decision evaluate(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Decision.NONE;

        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (isKnownApotheosisTome(itemId) || hasApotheosisTomeClass(stack.getItem())) {
            return new Decision(true, Reason.APOTHEOSIS_TOME,
                    itemId == null ? stack.getItem().getClass().getName() : itemId.toString());
        }

        // Vanilla signals first: isEnchanted() checks DataComponents.ENCHANTMENTS, not
        // STORED_ENCHANTMENTS, so minecraft:enchanted_book stays eligible for explicit crafting.
        if (stack.isDamageableItem()) {
            return new Decision(true, Reason.DAMAGEABLE, describe(stack));
        }
        if (stack.isEnchanted()) {
            return new Decision(true, Reason.ENCHANTED, describe(stack));
        }
        if (stack.has(DataComponents.FOOD)) {
            return new Decision(true, Reason.KNOWN_CONSUMABLE, describe(stack));
        }

        for (Probe probe : PROBES) {
            Optional<Decision> result;
            try {
                result = probe.classify(stack);
            } catch (Throwable t) {
                if (PROBE_WARNED.computeIfAbsent(probe, p -> new AtomicBoolean()).compareAndSet(false, true)) {
                    GuideTome.LOGGER.warn(
                            "Guide Tome: functional-item probe {} threw and will be ignored "
                                    + "(further failures from this probe are not logged)",
                            probe.getClass().getName(), t);
                }
                continue;
            }
            if (result != null && result.isPresent() && result.get().functional()) {
                return result.get();
            }
        }
        return Decision.NONE;
    }

    /** Immutable ids used by both runtime classification and the built-in hard-exclusion defaults. */
    public static Set<ResourceLocation> knownApotheosisTomeIds() {
        return KNOWN_APOTHEOSIS_TOMES;
    }

    /** Pure id check for diagnostics and regression tests; no Apotheosis/Apothic classes are loaded. */
    public static boolean isKnownApotheosisTome(ResourceLocation id) {
        return id != null && KNOWN_APOTHEOSIS_TOMES.contains(id);
    }

    /**
     * Matches the verified Apotheosis / Apothic Enchanting base classes by hierarchy name without
     * a compile-time or reflective class-load dependency. Also protects addon subclasses under
     * other namespaces.
     */
    public static boolean hasApotheosisTomeClass(Item item) {
        if (item == null) return false;
        for (Class<?> type = item.getClass(); type != null; type = type.getSuperclass()) {
            if (APOTHEOSIS_TOME_CLASSES.contains(type.getName())) return true;
        }
        return false;
    }

    public static Optional<String> functionalPathMarker(ResourceLocation id) {
        if (id == null) return Optional.empty();
        String path = id.getPath().toLowerCase(Locale.ROOT);
        for (String marker : FUNCTIONAL_PATH_MARKERS) {
            if (path.contains(marker)) return Optional.of(marker);
        }
        return Optional.empty();
    }

    private static String describe(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id == null ? "" : id.toString();
    }
}
