package com.otectus.guidetome.impl;

import com.otectus.guidetome.GuideTomeConfig;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.integration.VanillaBookAdapter;
import com.otectus.guidetome.item.ModItems;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Decides whether a crafting grid holds "one Guide Tome plus books, and nothing else".
 */
public final class TomeCraftingMatcher {

    private TomeCraftingMatcher() {}

    /** One accepted book ingredient: which slot it came from, its key, and the live stack. */
    public record Entry(int slot, BookKey key, ItemStack stack) {}

    /** An accepted grid. */
    public record Match(int tomeSlot, List<Entry> books) {}

    public static Optional<Match> scan(List<ItemStack> slots) {
        if (!GuideTomeConfig.absorbViaCrafting()) return Optional.empty();
        return scan(slots, TomeCraftingMatcher::isGuideTome, TomeCraftingMatcher::resolveBook);
    }

    public static Optional<Match> scan(CraftingInput input) {
        if (input == null) return Optional.empty();
        int size = input.size();
        List<ItemStack> slots = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            slots.add(input.getItem(i));
        }
        return scan(slots);
    }

    public static Optional<Match> scan(Container container) {
        if (container == null) return Optional.empty();
        int size = container.getContainerSize();
        List<ItemStack> slots = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            slots.add(container.getItem(i));
        }
        return scan(slots);
    }

    public static Optional<Match> scan(List<ItemStack> slots,
                                       Predicate<ItemStack> isTome,
                                       Function<ItemStack, Optional<BookKey>> bookResolver) {
        if (slots == null || slots.isEmpty()) return Optional.empty();

        int tomeSlot = -1;
        for (int i = 0; i < slots.size(); i++) {
            ItemStack stack = slots.get(i);
            if (stack == null || stack.isEmpty()) continue;
            if (isTome.test(stack)) {
                if (tomeSlot >= 0) return Optional.empty();
                tomeSlot = i;
            }
        }
        if (tomeSlot < 0) return Optional.empty();

        List<Entry> books = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            if (i == tomeSlot) continue;
            ItemStack stack = slots.get(i);
            if (stack == null || stack.isEmpty()) continue;
            Optional<BookKey> key = bookResolver.apply(stack);
            if (key.isEmpty()) return Optional.empty();
            books.add(new Entry(i, key.get(), stack));
        }
        if (books.isEmpty()) return Optional.empty();
        return Optional.of(new Match(tomeSlot, List.copyOf(books)));
    }

    public static int tomeSlot(CraftingInput input) {
        if (input == null) return -1;
        int found = -1;
        for (int i = 0, n = input.size(); i < n; i++) {
            if (!isGuideTome(input.getItem(i))) continue;
            if (found >= 0) return -1;
            found = i;
        }
        return found;
    }

    public static int tomeSlot(Container container) {
        if (container == null) return -1;
        int found = -1;
        for (int i = 0, n = container.getContainerSize(); i < n; i++) {
            if (!isGuideTome(container.getItem(i))) continue;
            if (found >= 0) return -1;
            found = i;
        }
        return found;
    }

    public static boolean hasAbsorbShape(CraftingInput input) {
        int tome = tomeSlot(input);
        if (tome < 0) return false;
        for (int i = 0, n = input.size(); i < n; i++) {
            if (i == tome) continue;
            if (!input.getItem(i).isEmpty()) return true;
        }
        return false;
    }

    public static boolean hasAbsorbShape(Container container) {
        int tome = tomeSlot(container);
        if (tome < 0) return false;
        for (int i = 0, n = container.getContainerSize(); i < n; i++) {
            if (i == tome) continue;
            if (!container.getItem(i).isEmpty()) return true;
        }
        return false;
    }

    public static boolean isGuideTome(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && ModItems.GUIDE_TOME.isBound() && stack.is(ModItems.GUIDE_TOME.get());
    }

    public static Optional<BookKey> resolveBook(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Optional.empty();
        if (AbsorptionPolicy.isExcludedForExplicitAction(stack)) return Optional.empty();
        if (GuideTomeConfig.craftingAcceptsVanillaBooks()) {
            Optional<BookKey> vanilla = VanillaBookAdapter.keyFor(stack);
            if (vanilla.isPresent()) return vanilla;
        }
        return AdapterRegistry.get().identifyForExplicitAction(stack);
    }
}
