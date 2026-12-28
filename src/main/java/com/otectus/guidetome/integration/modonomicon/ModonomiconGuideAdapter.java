package com.otectus.guidetome.integration.modonomicon;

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
 * Component-aware adapter for Modonomicon ({@code modonomicon}) on Minecraft 1.21.1 NeoForge.
 *
 * <p>Modonomicon 1.21.1 identifies books via the {@code modonomicon:book_id}
 * {@link DataComponentType} ({@code DataComponentRegistry.BOOK_ID}, verified on Modonomicon
 * 1.124.1-neoforge). Reading that component distinguishes every Modonomicon book (generic
 * {@code modonomicon:modonomicon}, colored variants, leaflets, and third-party
 * {@code ModonomiconItem} subclasses such as Occultism's Dictionary of Spirits) under its own
 * {@link BookKey} instead of collapsing them onto a single item id.
 */
public final class ModonomiconGuideAdapter implements GuideSystemAdapter {

    public static final ResourceLocation SYSTEM_ID = GuideTome.id("modonomicon");
    public static final ResourceLocation DEFAULT_BOOK_ITEM =
            ResourceLocation.fromNamespaceAndPath("modonomicon", "modonomicon");
    public static final ResourceLocation BOOK_ID_COMPONENT_ID =
            ResourceLocation.fromNamespaceAndPath("modonomicon", "book_id");
    /**
     * Occultism's {@code GuideBookItem} extends {@code ModonomiconItem} and stamps
     * {@code modonomicon:book_id = occultism:dictionary_of_spirits} only when opened or displayed
     * in creative tabs, not on freshly crafted stacks. Recognizing it here maps freshly crafted
     * and already-opened copies to the same {@link BookKey} while keeping Occultism's functional
     * spirit books ({@code book_of_binding_*}, {@code book_of_calling_*}, {@code taboo_book})
     * protected by {@code DEFAULT_BOOK_BLOCKLIST_MODS}.
     */
    public static final ResourceLocation OCCULTISM_DICTIONARY_ID =
            ResourceLocation.fromNamespaceAndPath("occultism", "dictionary_of_spirits");

    @Override
    public ResourceLocation systemId() {
        return SYSTEM_ID;
    }

    @Override
    public Optional<BookKey> identify(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Optional.empty();
        ResourceLocation bookId = readBookId(stack);
        if (bookId == null) return Optional.empty();
        return Optional.of(new BookKey(SYSTEM_ID, bookId));
    }

    public static ResourceLocation readBookId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        ResourceLocation direct = readBookIdFromStack(stack);
        if (direct != null) return direct;
        // Third-party ModonomiconItem subclasses may stamp modonomicon:book_id in
        // getDefaultInstance() rather than in crafting recipes. Checking the item's default
        // instance maps freshly crafted and already-opened copies to the same BookKey while
        // leaving blank generic Modonomicon templates returning null.
        ItemStack defaultInstance = stack.getItem().getDefaultInstance();
        if (defaultInstance != null && !defaultInstance.isEmpty() && defaultInstance != stack) {
            ResourceLocation fromDefault = readBookIdFromStack(defaultInstance);
            if (fromDefault != null) return fromDefault;
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (OCCULTISM_DICTIONARY_ID.equals(itemId)) {
            return OCCULTISM_DICTIONARY_ID;
        }
        return null;
    }

    private static ResourceLocation readBookIdFromStack(ItemStack stack) {
        if (!BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(BOOK_ID_COMPONENT_ID)) return null;
        DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(BOOK_ID_COMPONENT_ID);
        if (type == null) return null;
        Object val = stack.get(type);
        return val instanceof ResourceLocation rl ? rl : null;
    }

    @SuppressWarnings("unchecked")
    public static ItemStack synthesizeStack(ResourceLocation bookId) {
        if (bookId == null) return ItemStack.EMPTY;
        Item item = ItemRefs.resolve(DEFAULT_BOOK_ITEM);
        if (item == null) return ItemStack.EMPTY;
        if (!BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(BOOK_ID_COMPONENT_ID)) {
            return ItemStack.EMPTY;
        }
        DataComponentType<?> rawType = BuiltInRegistries.DATA_COMPONENT_TYPE.get(BOOK_ID_COMPONENT_ID);
        if (rawType == null) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(item);
        stack.set((DataComponentType<ResourceLocation>) rawType, bookId);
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

    @Override
    public void openServer(BookKey key, ServerPlayer serverPlayer) {
        openServer(key, serverPlayer, ItemStack.EMPTY);
    }

    @Override
    public void openServer(BookKey key, ServerPlayer serverPlayer, ItemStack sourceStack) {
        ItemStack opener = (sourceStack != null && !sourceStack.isEmpty())
                ? sourceStack
                : synthesizeStack(key.bookId());
        if (opener.isEmpty()) return;
        UseSimulator.simulateServerUse(opener, serverPlayer);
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
