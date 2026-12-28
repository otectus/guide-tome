package com.otectus.guidetome.integration.guideme;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.api.NameFormat;
import com.otectus.guidetome.impl.ItemRefs;
import com.otectus.guidetome.impl.UseSimulator;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/**
 * Component-aware adapter for GuideME ({@code guideme}) on Minecraft 1.21.1 NeoForge.
 *
 * <p>GuideME stores all guides on a shared {@code guideme:guide} item discriminated by the
 * {@code guideme:guide_id} {@link DataComponentType} ({@link ResourceLocation}). Identifying books
 * through that component gives every GuideME guidebook (AE2, ExtendedAE, Modern Industrialization,
 * etc.) its own distinct {@link BookKey} while preserving its exact retained stack, custom icon
 * model, display title, and client-side {@code GuideItem#use} open path.
 *
 * <p>Zero compile-time dependency on GuideME: all component resolution goes through
 * {@link BuiltInRegistries#DATA_COMPONENT_TYPE}.
 */
public final class GuideMeAdapter implements GuideSystemAdapter {

    public static final ResourceLocation SYSTEM_ID = GuideTome.id("guideme");
    public static final ResourceLocation GUIDE_ITEM_ID =
            ResourceLocation.fromNamespaceAndPath("guideme", "guide");
    public static final ResourceLocation GUIDE_ID_COMPONENT_ID =
            ResourceLocation.fromNamespaceAndPath("guideme", "guide_id");
    /**
     * Applied Energistics 2's craftable guide ({@code ae2:guide}) opens GuideME's {@code ae2:guide}
     * directly via {@code GuidesCommon.openGuide} without stamping {@code guideme:guide_id}.
     * Claiming it under the same {@link BookKey} avoids duplicate entries alongside
     * {@code guideme:guide[guideme:guide_id="ae2:guide"]} and keeps it working even when
     * {@code absorbUnknownBooks = false}.
     */
    public static final ResourceLocation AE2_GUIDE_ITEM_ID =
            ResourceLocation.fromNamespaceAndPath("ae2", "guide");

    @Override
    public ResourceLocation systemId() {
        return SYSTEM_ID;
    }

    @Override
    public Optional<BookKey> identify(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Optional.empty();
        ResourceLocation guideId = readGuideId(stack);
        if (guideId == null) return Optional.empty();
        return Optional.of(new BookKey(SYSTEM_ID, guideId));
    }

    public static ResourceLocation readGuideId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        ResourceLocation direct = readGuideIdFromStack(stack);
        if (direct != null) return direct;
        ItemStack defaultInstance = stack.getItem().getDefaultInstance();
        if (defaultInstance != null && !defaultInstance.isEmpty() && defaultInstance != stack) {
            ResourceLocation fromDefault = readGuideIdFromStack(defaultInstance);
            if (fromDefault != null) return fromDefault;
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (AE2_GUIDE_ITEM_ID.equals(itemId)) {
            return AE2_GUIDE_ITEM_ID;
        }
        return null;
    }

    private static ResourceLocation readGuideIdFromStack(ItemStack stack) {
        if (!BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(GUIDE_ID_COMPONENT_ID)) return null;
        DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(GUIDE_ID_COMPONENT_ID);
        if (type == null) return null;
        Object val = stack.get(type);
        return val instanceof ResourceLocation rl ? rl : null;
    }

    @SuppressWarnings("unchecked")
    public static ItemStack synthesizeStack(ResourceLocation guideId) {
        if (guideId == null) return ItemStack.EMPTY;
        Item item = ItemRefs.resolve(GUIDE_ITEM_ID);
        if (item == null) return ItemStack.EMPTY;
        if (!BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(GUIDE_ID_COMPONENT_ID)) {
            return ItemStack.EMPTY;
        }
        DataComponentType<?> rawType = BuiltInRegistries.DATA_COMPONENT_TYPE.get(GUIDE_ID_COMPONENT_ID);
        if (rawType == null) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(item);
        stack.set((DataComponentType<ResourceLocation>) rawType, guideId);
        return stack;
    }

    @Override
    public void open(BookKey key, Player clientPlayer) {
        open(key, clientPlayer, ItemStack.EMPTY);
    }

    @Override
    public void open(BookKey key, Player clientPlayer, ItemStack sourceStack) {
        if (!clientPlayer.level().isClientSide) return;
        ItemStack opener = (sourceStack != null && !sourceStack.isEmpty())
                ? sourceStack
                : synthesizeStack(key.bookId());
        if (opener.isEmpty()) {
            clientPlayer.displayClientMessage(
                    Component.translatable("guidetome.unknown_item", key.bookId().toString()), false);
            return;
        }
        UseSimulator.simulateClientUse(opener, clientPlayer);
    }

    /** GuideME opens strictly client-side via {@code GuideItem#use}; nothing to run server-side. */
    @Override
    public void openServer(BookKey key, ServerPlayer serverPlayer) {
        // intentionally empty
    }

    @Override
    public void openServer(BookKey key, ServerPlayer serverPlayer, ItemStack sourceStack) {
        // intentionally empty
    }

    @Override
    public Component displayName(BookKey key) {
        ItemStack synthesized = synthesizeStack(key.bookId());
        if (!synthesized.isEmpty()) return synthesized.getHoverName();
        return Component.literal(NameFormat.titleCase(key.bookId().getPath()));
    }

    @Override
    public Component displayName(BookKey key, ItemStack sourceStack) {
        if (sourceStack != null && !sourceStack.isEmpty()) return sourceStack.getHoverName();
        return displayName(key);
    }

    @Override
    public ItemStack displayIcon(BookKey key) {
        return synthesizeStack(key.bookId());
    }

    @Override
    public ItemStack displayIcon(BookKey key, ItemStack sourceStack) {
        if (sourceStack != null && !sourceStack.isEmpty()) return sourceStack;
        return displayIcon(key);
    }
}
