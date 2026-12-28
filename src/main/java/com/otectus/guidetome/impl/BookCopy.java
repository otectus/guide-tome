package com.otectus.guidetome.impl;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.GuideTomeConfig;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.IGuideTomeData;
import com.otectus.guidetome.capability.GuideTomeCapabilities;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.ArrayList;
import java.util.List;

/**
 * Duplicates one library entry into a physical book while <em>keeping</em> the entry.
 */
public final class BookCopy {

    private BookCopy() {}

    public enum Result {
        COPIED,
        DISABLED,
        RATE_LIMITED,
        NOT_UNLOCKED,
        NO_PHYSICAL_ITEM,
        NOT_COPYABLE,
        NO_COST_ITEM,
        DELIVERY_FAILED
    }

    public static Result copy(ServerPlayer player, BookKey key) {
        if (!GuideTomeConfig.allowBookCopying()) {
            player.displayClientMessage(Component.translatable("guidetome.copy.disabled"), false);
            return Result.DISABLED;
        }

        long now = player.server == null ? 0L : player.server.getTickCount();
        if (!RequestLimits.allow(RequestLimits.Kind.COPY, player, now)) {
            return Result.RATE_LIMITED;
        }

        IGuideTomeData data = GuideTomeCapabilities.get(player).orElse(null);
        if (data == null || !data.hasBook(key)) {
            player.displayClientMessage(Component.translatable("guidetome.copy.not_unlocked"), false);
            return Result.NOT_UNLOCKED;
        }

        ItemStack copy = BookExtraction.materialize(data, key);
        if (copy.isEmpty()) {
            player.displayClientMessage(
                    Component.translatable("guidetome.copy.no_item", key.bookId().toString()), false);
            return Result.NO_PHYSICAL_ITEM;
        }
        copy.setCount(1);
        if (!isCopyAllowed(copy, key)) {
            player.displayClientMessage(
                    Component.translatable("guidetome.copy.not_copyable", copy.getHoverName()), false);
            return Result.NOT_COPYABLE;
        }
        AbsorptionPolicy.markExtracted(copy);

        int cost = costFor(player);
        Inventory inv = player.getInventory();
        if (countPlainBooks(inv) < cost) {
            player.displayClientMessage(Component.translatable("guidetome.copy.no_book", cost), false);
            return Result.NO_COST_ITEM;
        }

        Component copyName = copy.getHoverName();
        List<ItemStack> charged = takePlainBooks(inv, cost);

        if (!ItemDelivery.deliver(player, copy)) {
            for (ItemStack refund : charged) {
                ItemDelivery.deliver(player, refund);
            }
            player.displayClientMessage(Component.translatable("guidetome.copy.delivery_failed"), false);
            return Result.DELIVERY_FAILED;
        }

        inv.setChanged();
        player.inventoryMenu.broadcastChanges();
        if (player.containerMenu != null && player.containerMenu != player.inventoryMenu) {
            player.containerMenu.broadcastChanges();
        }
        player.displayClientMessage(
                Component.translatable("guidetome.copy.success", copyName), false);
        return Result.COPIED;
    }

    public static ItemStack prepareCopy(IGuideTomeData data, BookKey key) {
        ItemStack copy = BookExtraction.materialize(data, key);
        if (copy.isEmpty()) return ItemStack.EMPTY;
        copy.setCount(1);
        if (!isCopyAllowed(copy, key)) return ItemStack.EMPTY;
        AbsorptionPolicy.markExtracted(copy);
        return copy;
    }

    public static boolean isCopyAllowed(ItemStack stack, BookKey expectedKey) {
        if (stack == null || stack.isEmpty() || expectedKey == null) return false;
        ItemStack unmarked = stack.copyWithCount(1);
        AbsorptionPolicy.clearExtracted(unmarked);
        try {
            if (AbsorptionPolicy.isExcludedForExplicitAction(unmarked)) return false;
        } catch (Throwable t) {
            GuideTome.LOGGER.error("Guide Tome: copy safety policy threw; refusing to copy", t);
            return false;
        }

        // These carry progression or gameplay state and must remain movable only through extraction.
        if (unmarked.is(Items.ENCHANTED_BOOK) || unmarked.is(Items.KNOWLEDGE_BOOK)
                || !unmarked.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty()) {
            return false;
        }

        if (unmarked.is(Items.BOOK) || unmarked.is(Items.WRITABLE_BOOK)
                || unmarked.is(Items.WRITTEN_BOOK)) {
            return true;
        }

        try {
            return AdapterRegistry.get().identifyForExplicitAction(unmarked)
                    .filter(expectedKey::equals)
                    .isPresent();
        } catch (Throwable t) {
            GuideTome.LOGGER.error("Guide Tome: copy recognition threw; refusing to copy", t);
            return false;
        }
    }

    public static int costFor(ServerPlayer player) {
        if (player.getAbilities().instabuild) return 0;
        return Math.max(0, GuideTomeConfig.bookCopyCost());
    }

    static int countPlainBooks(Inventory inv) {
        ItemStack plain = new ItemStack(Items.BOOK);
        int total = 0;
        for (ItemStack stack : inv.items) {
            if (ItemStack.isSameItemSameComponents(plain, stack)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    static List<ItemStack> takePlainBooks(Inventory inv, int count) {
        List<ItemStack> taken = new ArrayList<>();
        int remaining = count;
        ItemStack plain = new ItemStack(Items.BOOK);
        for (int i = 0; i < inv.items.size() && remaining > 0; i++) {
            if (!ItemStack.isSameItemSameComponents(plain, inv.items.get(i))) continue;
            ItemStack removed = inv.removeItem(i, remaining);
            if (removed.isEmpty()) continue;
            remaining -= removed.getCount();
            taken.add(removed);
        }
        return taken;
    }
}
