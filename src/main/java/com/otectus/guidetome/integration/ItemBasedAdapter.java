package com.otectus.guidetome.integration;

import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.impl.ItemRefs;
import com.otectus.guidetome.impl.UseSimulator;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Adapter for simple guide books represented by a single registered item.
 * Identification is by item registry key; opening uses {@link UseSimulator}.
 */
public class ItemBasedAdapter implements GuideSystemAdapter {

    private final ResourceLocation systemId;
    private final ResourceLocation itemId;
    private final Component displayName;

    public ItemBasedAdapter(ResourceLocation systemId, ResourceLocation itemId, Component displayName) {
        this.systemId = systemId;
        this.itemId = itemId;
        this.displayName = displayName;
    }

    @Override
    public ResourceLocation systemId() {
        return systemId;
    }

    @Override
    public Optional<BookKey> identify(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Optional.empty();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!itemId.equals(id)) return Optional.empty();
        return Optional.of(new BookKey(systemId, itemId));
    }

    @Override
    public void open(BookKey key, Player clientPlayer) {
        open(key, clientPlayer, ItemStack.EMPTY);
    }

    @Override
    public void open(BookKey key, Player clientPlayer, ItemStack sourceStack) {
        if (!clientPlayer.level().isClientSide) return;
        ItemStack opener = ItemRefs.openerFor(itemId, sourceStack);
        if (opener.isEmpty()) {
            clientPlayer.displayClientMessage(
                    Component.translatable("guidetome.unknown_item", itemId.toString()), false);
            return;
        }
        UseSimulator.simulateClientUse(opener, clientPlayer);
    }

    @Override
    public void openServer(BookKey key, ServerPlayer serverPlayer, ItemStack sourceStack) {
        ItemStack opener = ItemRefs.openerFor(itemId, sourceStack);
        if (opener.isEmpty()) return;
        UseSimulator.simulateServerUse(opener, serverPlayer);
    }

    @Override
    public boolean supportsBulkEnumeration() {
        return true;
    }

    @Override
    public Collection<BookKey> enumerateAll() {
        return List.of(new BookKey(systemId, itemId));
    }

    @Override
    public Component displayName(BookKey key) {
        return displayName;
    }

    @Override
    public ItemStack displayIcon(BookKey key) {
        return ItemRefs.stackOf(itemId);
    }
}
