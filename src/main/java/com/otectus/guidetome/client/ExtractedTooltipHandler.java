package com.otectus.guidetome.client;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.impl.AbsorptionPolicy;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Explains the extraction marker on the book itself.
 *
 * <p>Without this the marker is invisible: a book the player pulled out of the tome looks identical
 * to any other copy, yet behaves differently (the sweep leaves it alone), and the way to put it back
 * is undiscoverable.
 */
@Mod.EventBusSubscriber(modid = GuideTome.MOD_ID, value = Dist.CLIENT)
public final class ExtractedTooltipHandler {

    private ExtractedTooltipHandler() {}

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        if (!AbsorptionPolicy.isExtracted(event.getItemStack())) return;
        event.getToolTip().add(Component.translatable("guidetome.tooltip.extracted")
                .withStyle(ChatFormatting.GRAY));
        event.getToolTip().add(Component.translatable("guidetome.tooltip.reabsorb")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
