package com.otectus.guidetome.item;

import com.otectus.guidetome.impl.AbsorptionPolicy;
import com.otectus.guidetome.impl.ExplicitReabsorption;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

public class GuideTomeItem extends Item {

    public GuideTomeItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // Quick reabsorb: sneak-use the tome with an extracted book in the offhand. The result must
        // never be PASS on either side, or vanilla goes on to call the offhand book's own use().
        if (hand == InteractionHand.MAIN_HAND && player.isShiftKeyDown()
                && AbsorptionPolicy.isExtracted(player.getOffhandItem())) {
            if (player instanceof ServerPlayer sp) {
                ExplicitReabsorption.reabsorbHeld(sp, player.getOffhandItem());
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        if (level.isClientSide()) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> com.otectus.guidetome.client.ClientHooks::openGuideTomeScreen);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
