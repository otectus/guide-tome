package com.otectus.guidetome.integration.ironsspellbooks;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.impl.FunctionalItemDetector;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

/**
 * Structural protection for Iron's Spells 'n Spellbooks: scrolls, spellbooks and spell containers
 * are book-shaped functional items and must never be absorbed, whatever a stale config says.
 */
public final class IronsSpellbooksDetector implements FunctionalItemDetector.Probe {

    private static final String MOD_ID = "irons_spellbooks";
    private static final String SCROLL_CLASS = "io.redspace.ironsspellbooks.api.item.IScroll";
    private static final String SPELL_BOOK_CLASS = "io.redspace.ironsspellbooks.item.SpellBook";
    private static final String SPELL_BOOK_INTERFACE = "io.redspace.ironsspellbooks.api.item.ISpellbook";
    private static final String SPELL_CONTAINER_CLASS =
            "io.redspace.ironsspellbooks.api.spells.ISpellContainer";

    private final Predicate<ItemStack> scroll;
    private final Predicate<ItemStack> spellBook;
    private final Predicate<ItemStack> container;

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
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return Optional.of(new FunctionalItemDetector.Decision(
                true, reason, id == null ? "" : id.toString()));
    }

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
        Class<?> spellBookCls = tryLoad(SPELL_BOOK_CLASS, loader);
        Class<?> spellBookIface = tryLoad(SPELL_BOOK_INTERFACE, loader);
        if (spellBookCls != null || spellBookIface != null) {
            final Class<?> cls = spellBookCls;
            final Class<?> iface = spellBookIface;
            spellBook = s -> (cls != null && cls.isInstance(s.getItem()))
                    || (iface != null && iface.isInstance(s.getItem()));
            any = true;
        } else {
            GuideTome.LOGGER.warn("Guide Tome: could not resolve {} or {} — Iron's spellbook check disabled",
                    SPELL_BOOK_CLASS, SPELL_BOOK_INTERFACE);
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

    private static Class<?> tryLoad(String className, ClassLoader loader) {
        try {
            return Class.forName(className, false, loader);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void install() {
        try {
            ModList list = ModList.get();
            if (list == null || !list.isLoaded(MOD_ID)) return;
        } catch (Throwable t) {
            return;
        }
        reflective().ifPresent(detector -> {
            FunctionalItemDetector.registerProbe(detector);
            GuideTome.LOGGER.info("Guide Tome: Iron's Spells 'n Spellbooks functional-item probe installed");
        });
    }
}
