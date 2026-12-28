package com.otectus.guidetome.integration.ironsspellbooks;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.impl.FunctionalItemDetector;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

/**
 * Structural protection for Iron's Spells 'n Spellbooks: scrolls, spellbooks and spell containers
 * are book-shaped functional items and must never be absorbed, whatever a stale config says.
 *
 * <p>Iron's is a soft dependency, so no {@code io.redspace} type may appear in a signature or an
 * import — the JVM would resolve it eagerly on a pack without the mod. Everything is reached
 * through {@link Class#forName(String, boolean, ClassLoader)} and a {@link MethodHandle}, resolved
 * once at install. Each of the three checks is resolved independently: one missing class disables
 * only that check.
 */
public final class IronsSpellbooksDetector implements FunctionalItemDetector.Probe {

    private static final String MOD_ID = "irons_spellbooks";
    private static final String SCROLL_CLASS = "io.redspace.ironsspellbooks.api.item.IScroll";
    private static final String SPELL_BOOK_CLASS = "io.redspace.ironsspellbooks.item.SpellBook";
    private static final String SPELL_BOOK_IFACE = "io.redspace.ironsspellbooks.api.item.ISpellbook";
    private static final String SPELL_CONTAINER_CLASS =
            "io.redspace.ironsspellbooks.api.spells.ISpellContainer";

    private final Predicate<ItemStack> scroll;
    private final Predicate<ItemStack> spellBook;
    private final Predicate<ItemStack> container;

    /** Latched after the first failure of any predicate, so a broken check is reported once. */
    private final AtomicBoolean warned = new AtomicBoolean();

    IronsSpellbooksDetector(Predicate<ItemStack> scroll, Predicate<ItemStack> spellBook,
                            Predicate<ItemStack> container) {
        this.scroll = scroll;
        this.spellBook = spellBook;
        this.container = container;
    }

    @Override
    public Optional<FunctionalItemDetector.Decision> classify(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Optional.empty();
        if (test(scroll, stack)) return decision(FunctionalItemDetector.Reason.IRON_SCROLL, stack);
        if (test(spellBook, stack)) return decision(FunctionalItemDetector.Reason.IRON_SPELLBOOK, stack);
        if (test(container, stack)) {
            return decision(FunctionalItemDetector.Reason.IRON_SPELL_CONTAINER, stack);
        }
        return Optional.empty();
    }

    private Optional<FunctionalItemDetector.Decision> decision(FunctionalItemDetector.Reason reason,
                                                               ItemStack stack) {
        var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return Optional.of(new FunctionalItemDetector.Decision(
                true, reason, id == null ? "" : id.toString()));
    }

    /** A predicate that throws is "no signal", now and on every later call. */
    private boolean test(Predicate<ItemStack> predicate, ItemStack stack) {
        try {
            return predicate.test(stack);
        } catch (Throwable t) {
            if (warned.compareAndSet(false, true)) {
                GuideTome.LOGGER.warn(
                        "Guide Tome: Iron's Spells check threw and is treated as no signal "
                                + "(further failures are not logged)", t);
            }
            return false;
        }
    }

    /**
     * Resolves the three checks reflectively. Returns empty only when all three failed — with none
     * of them the probe could never say anything.
     */
    public static Optional<IronsSpellbooksDetector> reflective() {
        ClassLoader loader = GuideTome.class.getClassLoader();
        boolean any = false;

        Predicate<ItemStack> scroll = s -> false;
        try {
            Class<?> cls = Class.forName(SCROLL_CLASS, false, loader);
            scroll = s -> cls.isInstance(s.getItem());
            any = true;
        } catch (Throwable t) {
            GuideTome.LOGGER.warn("Guide Tome: could not resolve {} — Iron's scroll check disabled",
                    SCROLL_CLASS, t);
        }

        Predicate<ItemStack> spellBook = s -> false;
        Class<?> spellBookClass = null;
        Class<?> spellBookIface = null;
        try {
            spellBookClass = Class.forName(SPELL_BOOK_CLASS, false, loader);
        } catch (Throwable ignored) {}
        try {
            spellBookIface = Class.forName(SPELL_BOOK_IFACE, false, loader);
        } catch (Throwable ignored) {}
        if (spellBookClass != null || spellBookIface != null) {
            final Class<?> bookCls = spellBookClass;
            final Class<?> bookIface = spellBookIface;
            spellBook = s -> (bookCls != null && bookCls.isInstance(s.getItem()))
                    || (bookIface != null && bookIface.isInstance(s.getItem()));
            any = true;
        } else {
            GuideTome.LOGGER.warn("Guide Tome: could not resolve {} or {} — Iron's spellbook check disabled",
                    SPELL_BOOK_CLASS, SPELL_BOOK_IFACE);
        }

        Predicate<ItemStack> container = s -> false;
        try {
            Class<?> cls = Class.forName(SPELL_CONTAINER_CLASS, false, loader);
            MethodHandle handle = MethodHandles.publicLookup().findStatic(cls, "isSpellContainer",
                    MethodType.methodType(boolean.class, ItemStack.class));
            container = s -> {
                try {
                    return (boolean) handle.invokeExact(s);
                } catch (Throwable t) {
                    throw new IllegalStateException("ISpellContainer.isSpellContainer failed", t);
                }
            };
            any = true;
        } catch (Throwable t) {
            GuideTome.LOGGER.warn(
                    "Guide Tome: could not resolve {}.isSpellContainer — Iron's spell container check disabled",
                    SPELL_CONTAINER_CLASS, t);
        }

        return any ? Optional.of(new IronsSpellbooksDetector(scroll, spellBook, container))
                : Optional.empty();
    }

    /** Registers the probe when Iron's is present. Called from {@code ModIntegrations.setupAll()}. */
    public static void install() {
        try {
            ModList list = ModList.get();
            if (list == null || !list.isLoaded(MOD_ID)) return;
        } catch (Throwable t) {
            // ModList is only meaningful inside a running Forge environment; fail closed.
            return;
        }
        reflective().ifPresent(detector -> {
            FunctionalItemDetector.registerProbe(detector);
            GuideTome.LOGGER.info("Guide Tome: Iron's Spells 'n Spellbooks functional-item probe installed");
        });
    }
}
