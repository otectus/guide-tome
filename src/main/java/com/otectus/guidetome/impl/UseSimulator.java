package com.otectus.guidetome.impl;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.item.ModDataComponents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Replays native book {@code use()} calls on whichever logical side handles the opening path:
 * temporarily swaps the selected hotbar slot for a synthetic "virtual" stack, invokes its
 * {@code use} method, then restores the original stack no matter what happens. The synthetic
 * stack is tagged with {@link ModDataComponents#VIRTUAL} so safety filters ignore it if a mod
 * tries to inspect or absorb it.
 */
public final class UseSimulator {

    public static final String VIRTUAL_TAG = "guidetome:virtual";

    private UseSimulator() {}

    public static void simulateClientUse(ItemStack fakeStack, Player player) {
        if (!player.level().isClientSide) return;
        if (!player.isLocalPlayer()) return;
        if (isUnusable(fakeStack)) {
            GuideTome.LOGGER.warn("UseSimulator: refusing to simulate use of an empty stack");
            player.displayClientMessage(
                    Component.translatable("guidetome.open_no_item"), false);
            return;
        }

        fakeStack = prepare(fakeStack);

        Inventory inv = player.getInventory();
        int slot = inv.selected;
        ItemStack original = inv.items.get(slot);
        inv.items.set(slot, fakeStack);
        try {
            InteractionResultHolder<ItemStack> result =
                    fakeStack.getItem().use(player.level(), player, InteractionHand.MAIN_HAND);
            if (GuideTome.LOGGER.isDebugEnabled()) {
                GuideTome.LOGGER.debug("UseSimulator: {} -> {}", fakeStack.getItem(), result.getResult());
            }
        } catch (Throwable t) {
            GuideTome.LOGGER.warn("UseSimulator: foreign use() threw for {}", fakeStack.getItem(), t);
            player.displayClientMessage(
                    Component.translatable("guidetome.open_failed", fakeStack.getHoverName()), false);
        } finally {
            restore(inv, slot, fakeStack, original);
        }
    }

    public static void simulateServerUse(ItemStack fakeStack, ServerPlayer player) {
        if (player.level().isClientSide) return;
        if (isUnusable(fakeStack)) {
            GuideTome.LOGGER.warn("UseSimulator(server): refusing to simulate use of an empty stack");
            return;
        }

        fakeStack = prepare(fakeStack);

        Inventory inv = player.getInventory();
        int slot = inv.selected;
        ItemStack original = inv.items.get(slot);
        inv.items.set(slot, fakeStack);
        try {
            InteractionResultHolder<ItemStack> result =
                    fakeStack.getItem().use(player.level(), player, InteractionHand.MAIN_HAND);
            if (GuideTome.LOGGER.isDebugEnabled()) {
                GuideTome.LOGGER.debug("UseSimulator(server): {} -> {}", fakeStack.getItem(), result.getResult());
            }
        } catch (Throwable t) {
            GuideTome.LOGGER.warn("UseSimulator(server): foreign use() threw for {}", fakeStack.getItem(), t);
        } finally {
            restore(inv, slot, fakeStack, original);
        }
    }

    public static boolean isUnusable(ItemStack stack) {
        return stack == null || stack.isEmpty();
    }

    /** Defensive one-item copy carrying the virtual marker. Never called with an empty stack. */
    private static ItemStack prepare(ItemStack source) {
        ItemStack fake = source.copy();
        fake.setCount(1);
        markVirtual(fake);
        return fake;
    }

    public static void markVirtual(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        if (ModDataComponents.VIRTUAL.isBound()) {
            stack.set(ModDataComponents.VIRTUAL.get(), Unit.INSTANCE);
        } else {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean(VIRTUAL_TAG, true));
        }
    }

    private static void restore(Inventory inv, int slot, ItemStack fake, ItemStack original) {
        ItemStack current = inv.items.get(slot);
        if (current != fake && !current.isEmpty() && !isVirtual(current)) {
            GuideTome.LOGGER.warn(
                    "UseSimulator: foreign use() replaced the simulated slot with {}; discarding it and "
                            + "restoring the player's own stack", current);
        }
        inv.items.set(slot, original);
    }

    public static boolean isVirtual(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (ModDataComponents.VIRTUAL.isBound() && stack.has(ModDataComponents.VIRTUAL.get())) {
            return true;
        }
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        return customData != null && customData.copyTag().getBoolean(VIRTUAL_TAG);
    }
}
