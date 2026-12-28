package com.otectus.guidetome.event;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.capability.GuideTomeCapabilities;
import com.otectus.guidetome.item.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

import java.util.Iterator;

/**
 * Makes the Guide Tome behave as a soulbound item: any tome in a player's drop list at death is
 * removed and its count is stashed in the player's {@link com.otectus.guidetome.api.IGuideTomeData}
 * attachment. The stash is drained back into the new player's inventory by
 * {@link CapabilityEvents#onPlayerClone} during respawn.
 */
@EventBusSubscriber(modid = GuideTome.MOD_ID)
public final class SoulboundHandler {

    private SoulboundHandler() {}

    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        Item tome = ModItems.GUIDE_TOME.get();
        int stashed = 0;
        Iterator<ItemEntity> it = event.getDrops().iterator();
        while (it.hasNext()) {
            ItemEntity ie = it.next();
            ItemStack stack = ie.getItem();
            if (stack.is(tome)) {
                stashed += stack.getCount();
                it.remove();
            }
        }
        if (stashed > 0) {
            final int finalStashed = stashed;
            GuideTomeCapabilities.get(sp)
                    .ifPresent(data -> data.setStashedTomes(data.getStashedTomes() + finalStashed));
        }
    }
}
