package com.otectus.guidetome.integration.curios;

import com.otectus.guidetome.item.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurio;
import top.theillusivec4.curios.api.type.capability.ICurioItem;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

import javax.annotation.Nonnull;

/**
 * The only class in this mod that names a Curios type.
 *
 * <p>Reached exclusively through {@link CuriosSupport}, which checks {@code ModList} first.
 */
final class CuriosIntegration {

    private CuriosIntegration() {}

    static void register() {
        CuriosApi.registerCurio(ModItems.GUIDE_TOME.get(), new GuideTomeCurio());
    }

    static boolean isTomeEquipped(Player player) {
        return CuriosApi.getCuriosInventory(player)
                .map(inventory -> inventory.isEquipped(ModItems.GUIDE_TOME.get()))
                .orElse(false);
    }

    static boolean tryEquip(ServerPlayer player, ItemStack tome) {
        return CuriosApi.getCuriosInventory(player)
                .flatMap(inventory -> inventory.getStacksHandler(CuriosSupport.SLOT))
                .map(handler -> {
                    IDynamicStackHandler stacks = handler.getStacks();
                    if (stacks.getSlots() < 1 || !stacks.getStackInSlot(0).isEmpty()) return false;
                    stacks.setStackInSlot(0, tome.copy());
                    return true;
                })
                .orElse(false);
    }

    /**
     * Keeps the tome in its slot through death (NeoForge 1.21.1 Curios 9.x 4-argument overload).
     */
    private static final class GuideTomeCurio implements ICurioItem {

        @Nonnull
        @Override
        public ICurio.DropRule getDropRule(SlotContext slotContext, DamageSource source,
                                           boolean recentlyHit, ItemStack stack) {
            return ICurio.DropRule.ALWAYS_KEEP;
        }
    }
}
