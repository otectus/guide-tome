package com.otectus.guidetome.gametest;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BookItem;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.List;

/**
 * Blank functional tome shapes and component-keyed guide fixtures at the actual IDs, loaded only
 * by the headless GameTest source set (never shipped in the release JAR).
 */
@Mod("guidetome_gametest")
public final class AbsorptionSafetyFixtures {

    public static final List<String> APOTHEOSIS_TOMES = List.of(
            "boots_tome", "bow_tome", "chestplate_tome", "helmet_tome", "leggings_tome",
            "fishing_tome", "other_tome", "pickaxe_tome", "weapon_tome",
            "scrap_tome", "improved_scrap_tome", "extraction_tome");

    public static final DataComponentType<ResourceLocation> GUIDEME_GUIDE_ID =
            DataComponentType.<ResourceLocation>builder()
                    .persistent(ResourceLocation.CODEC)
                    .networkSynchronized(ResourceLocation.STREAM_CODEC)
                    .build();

    public static final DataComponentType<ResourceLocation> MODONOMICON_BOOK_ID =
            DataComponentType.<ResourceLocation>builder()
                    .persistent(ResourceLocation.CODEC)
                    .networkSynchronized(ResourceLocation.STREAM_CODEC)
                    .build();

    public AbsorptionSafetyFixtures(IEventBus modBus) {
        modBus.addListener(AbsorptionSafetyFixtures::register);
    }

    public static void register(RegisterEvent event) {
        if (event.getRegistryKey().equals(Registries.ITEM)) {
            for (String path : APOTHEOSIS_TOMES) {
                event.register(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("apotheosis", path),
                        () -> new BookItem(new Item.Properties()));
                event.register(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("apothic_enchanting", path),
                        () -> new BookItem(new Item.Properties()));
            }
            event.register(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("guideme", "guide"),
                    () -> new Item(new Item.Properties().stacksTo(1)));
            event.register(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("modonomicon", "modonomicon"),
                    () -> new Item(new Item.Properties().stacksTo(1)));
        } else if (event.getRegistryKey().equals(Registries.DATA_COMPONENT_TYPE)) {
            event.register(Registries.DATA_COMPONENT_TYPE,
                    ResourceLocation.fromNamespaceAndPath("guideme", "guide_id"),
                    () -> GUIDEME_GUIDE_ID);
            event.register(Registries.DATA_COMPONENT_TYPE,
                    ResourceLocation.fromNamespaceAndPath("modonomicon", "book_id"),
                    () -> MODONOMICON_BOOK_ID);
        }
    }
}
