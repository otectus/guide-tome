package com.otectus.guidetome.impl;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Safe registry lookups for item ids.
 *
 * <p>{@link BuiltInRegistries#ITEM} is a defaulted registry that returns {@code minecraft:air}
 * rather than {@code null} for unregistered ids. Resolution goes through {@code containsKey} first
 * so unregistered ids reliably resolve to {@code null} / {@link ItemStack#EMPTY}.
 */
public final class ItemRefs {

    private ItemRefs() {}

    /** @return the registered item for {@code id}, or {@code null} if no item is registered under it. */
    @Nullable
    public static Item resolve(@Nullable ResourceLocation id) {
        if (id == null) return null;
        if (!BuiltInRegistries.ITEM.containsKey(id)) return null;
        return BuiltInRegistries.ITEM.get(id);
    }

    /** @return true if an item is registered under {@code id}. */
    public static boolean exists(@Nullable ResourceLocation id) {
        return id != null && BuiltInRegistries.ITEM.containsKey(id);
    }

    /**
     * One-item stack for {@code id}, or {@link ItemStack#EMPTY} when the id is not registered.
     * Never returns a stack of {@code minecraft:air} for an unknown id.
     */
    public static ItemStack stackOf(@Nullable ResourceLocation id) {
        Item item = resolve(id);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    /**
     * Picks the stack an adapter should replay through the use simulator: the retained source stack
     * when one survived, otherwise a fresh stack for {@code id}. Returns {@link ItemStack#EMPTY}
     * when neither is usable, so callers can fail closed instead of simulating with an empty stack.
     */
    public static ItemStack openerFor(@Nullable ResourceLocation id, @Nullable ItemStack sourceStack) {
        if (sourceStack != null && !sourceStack.isEmpty()) return sourceStack;
        return stackOf(id);
    }
}
