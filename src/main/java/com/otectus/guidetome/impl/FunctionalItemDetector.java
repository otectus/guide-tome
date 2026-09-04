package com.otectus.guidetome.impl;

import com.otectus.guidetome.GuideTome;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Structural test for "this item does something when you use it" — a spell scroll, a spellbook, a
 * tool — as opposed to documentation the Guide Tome may absorb.
 *
 * <p>Inspection only: nothing here ever calls {@code use()}. The vanilla signals are checked first
 * because they need no mod to be loaded, then any probe a mod-specific integration registered, in
 * registration order; the first positive answer wins.
 *
 * <p>{@link #FUNCTIONAL_PATH_MARKERS} is deliberately <em>not</em> consulted by {@link #evaluate}.
 * A substring in a registry path is a hint, not a rule: it stays advisory for the keyword heuristic
 * and for {@code /guidetome debug identify}, so a mis-named guide can still be rescued by the
 * {@code #guidetome:guide_books} tag or an explicit adapter.
 */
public final class FunctionalItemDetector {

    private FunctionalItemDetector() {}

    public enum Reason {
        NONE,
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

    /** Path substrings that mark an item as functional gear rather than documentation. */
    public static final List<String> FUNCTIONAL_PATH_MARKERS =
            List.of("spell", "scroll", "caster", "focus", "rune", "wand", "skill",
                    "level", "experience", "xp", "summon", "ability", "upgrade",
                    "necromancer");

    /** Logged at most once per probe, so a broken integration cannot spam a session. */
    private static final java.util.Map<Probe, AtomicBoolean> PROBE_WARNED =
            new java.util.concurrent.ConcurrentHashMap<>();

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

        // Vanilla signals first: they cost nothing and hold on every pack. isEnchanted() reads the
        // live Enchantments list, not StoredEnchantments, so minecraft:enchanted_book stays clean.
        if (stack.isDamageableItem()) {
            return new Decision(true, Reason.DAMAGEABLE, describe(stack));
        }
        if (stack.isEnchanted()) {
            return new Decision(true, Reason.ENCHANTED, describe(stack));
        }
        if (stack.getItem().isEdible()) {
            return new Decision(true, Reason.KNOWN_CONSUMABLE, describe(stack));
        }

        for (Probe probe : PROBES) {
            Optional<Decision> result;
            try {
                result = probe.classify(stack);
            } catch (Throwable t) {
                // A probe reaches into another mod by reflection; a failure there must never abort a
                // pickup or a craft. Treat it as no signal and say so once.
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

    /**
     * First {@link #FUNCTIONAL_PATH_MARKERS} entry contained in the id's lower-cased path. Advisory
     * only — see the class javadoc.
     */
    public static Optional<String> functionalPathMarker(ResourceLocation id) {
        if (id == null) return Optional.empty();
        String path = id.getPath().toLowerCase(Locale.ROOT);
        for (String marker : FUNCTIONAL_PATH_MARKERS) {
            if (path.contains(marker)) return Optional.of(marker);
        }
        return Optional.empty();
    }

    private static String describe(ItemStack stack) {
        ResourceLocation id =
                net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id == null ? "" : id.toString();
    }
}
