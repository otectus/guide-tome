package com.otectus.guidetome.event;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.capability.GuideTomeCapabilities;
import com.otectus.guidetome.item.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Iterator;

/**
 * Makes the Guide Tome behave as a soulbound item: any tome in a player's
 * drop list at death is removed and its count is stashed in the player's
 * {@link com.otectus.guidetome.api.IGuideTomeData} capability. The stash is
 * drained back into the new player's inventory by
 * {@link CapabilityEvents#onPlayerClone} during respawn.
 */
@Mod.EventBusSubscriber(modid = GuideTome.MOD_ID)
public final class SoulboundHandler {

    private SoulboundHandler() {}

    /**
     * Note the Curios interaction: the {@code guide_tome} curio slot declares
     * {@code drop_rule: ALWAYS_KEEP} and the item declares the same rule, so an <em>equipped</em>
     * tome is left in its slot and never reaches this event's drop list. The two mechanisms look
     * like they should collide and do not — this handler only ever sees tomes that were carried in
     * the inventory.
     */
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
            sp.getCapability(GuideTomeCapabilities.PLAYER_DATA)
                    .ifPresent(data -> data.setStashedTomes(data.getStashedTomes() + finalStashed));
        }
    }
}
