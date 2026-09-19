package com.otectus.guidetome.gametest;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BookItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegisterEvent;

import java.util.List;

/** Blank functional tome shapes at the actual IDs, loaded only by the GameTest source set. */
@Mod.EventBusSubscriber(modid = "guidetome", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class AbsorptionSafetyFixtures {
    public static final List<String> APOTHEOSIS_TOMES = List.of("boots_tome", "bow_tome", "chestplate_tome",
            "helmet_tome", "leggings_tome", "fishing_tome", "other_tome", "pickaxe_tome",
            "weapon_tome", "scrap_tome", "improved_scrap_tome", "extraction_tome");

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        for (String path : APOTHEOSIS_TOMES) {
            event.register(Registries.ITEM, new ResourceLocation("apotheosis", path),
                    () -> new BookItem(new Item.Properties()));
        }
    }
}
