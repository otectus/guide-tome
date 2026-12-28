package com.otectus.guidetome.client;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.impl.AbsorptionPolicy;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Explains the extraction marker on the book itself.
 */
@EventBusSubscriber(modid = GuideTome.MOD_ID, value = Dist.CLIENT)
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
