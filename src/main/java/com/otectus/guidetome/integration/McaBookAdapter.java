package com.otectus.guidetome.integration;

import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.impl.ItemRefs;
import com.otectus.guidetome.impl.UseSimulator;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

/**
 * Adapter for MCA Reborn books. MCA's {@code ExtendedWrittenBookItem#use} sends a server-to-client
 * {@code OpenGuiRequest(BOOK)} whose client handler checks {@code player.getItemInHand(MAIN_HAND)},
 * which fails when {@link UseSimulator} has already restored the player's hand. For those items,
 * open MCA's {@code ExtendedBookScreen} directly on the client with the retained stack; other MCA
 * items ({@code book_blueprint}, {@code family_tree}, {@code civil_registry}) continue using
 * {@link UseSimulator} on both sides.
 */
public final class McaBookAdapter extends ItemBasedAdapter {

    private final ResourceLocation mcaItemId;

    public McaBookAdapter(ResourceLocation systemId, ResourceLocation itemId, Component displayName) {
        super(systemId, itemId, displayName);
        this.mcaItemId = itemId;
    }

    public static boolean isExtendedWrittenBook(Item item) {
        if (item == null) return false;
        for (Class<?> c = item.getClass(); c != null; c = c.getSuperclass()) {
            if ("ExtendedWrittenBookItem".equals(c.getSimpleName())
                    && c.getName().contains(".mca.item.")) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void open(BookKey key, Player clientPlayer, ItemStack sourceStack) {
        if (!clientPlayer.level().isClientSide) return;
        ItemStack opener = ItemRefs.openerFor(mcaItemId, sourceStack);
        if (opener.isEmpty()) {
            clientPlayer.displayClientMessage(
                    Component.translatable("guidetome.unknown_item", mcaItemId.toString()), false);
            return;
        }
        if (isExtendedWrittenBook(opener.getItem())) {
            Boolean opened = DistExecutor.unsafeCallWhenOn(Dist.CLIENT,
                    () -> () -> com.otectus.guidetome.client.ClientHooks.openMcaExtendedBook(opener));
            if (Boolean.TRUE.equals(opened)) {
                return;
            }
        }
        UseSimulator.simulateClientUse(opener, clientPlayer);
    }

    @Override
    public void openServer(BookKey key, ServerPlayer serverPlayer, ItemStack sourceStack) {
        ItemStack opener = ItemRefs.openerFor(mcaItemId, sourceStack);
        if (opener.isEmpty() || isExtendedWrittenBook(opener.getItem())) return;
        super.openServer(key, serverPlayer, sourceStack);
    }
}
