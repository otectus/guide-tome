package com.otectus.guidetome.integration.modonomicon;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.api.NameFormat;
import com.otectus.guidetome.impl.ItemRefs;
import com.otectus.guidetome.impl.UseSimulator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/**
 * NBT-aware adapter for Modonomicon on Minecraft 1.20.1 Forge.
 *
 * <p>Modonomicon 1.20.1 identifies books via the {@code "modonomicon:book_id"} string NBT tag
 * (verified on {@code ModonomiconItem#getBookId} in Modonomicon 1.79.3). Keying on that tag gives
 * every Modonomicon book (generic, colored variants, leaflets, and third-party
 * {@code ModonomiconItem} subclasses) its own distinct {@link BookKey} while leaving blank
 * untagged template items unabsorbed.
 */
public final class ModonomiconGuideAdapter implements GuideSystemAdapter {

    public static final ResourceLocation SYSTEM_ID =
            new ResourceLocation(GuideTome.MOD_ID, "modonomicon");
    public static final ResourceLocation DEFAULT_BOOK_ITEM =
            new ResourceLocation("modonomicon", "modonomicon");
    public static final ResourceLocation OCCULTISM_DICTIONARY_ID =
            new ResourceLocation("occultism", "dictionary_of_spirits");
    public static final String NBT_BOOK_ID_KEY = "modonomicon:book_id";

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
        return readBookId(stack, stack.getItem()::getDefaultInstance);
    }

    static ResourceLocation readBookId(ItemStack stack, java.util.function.Supplier<ItemStack> defaultInstanceSupplier) {
        if (stack == null || stack.isEmpty()) return null;
        ResourceLocation direct = readBookIdFromStack(stack);
        if (direct != null) return direct;
        ItemStack defaultInstance = defaultInstanceSupplier.get();
        if (defaultInstance != null && !defaultInstance.isEmpty() && defaultInstance != stack) {
            ResourceLocation fromDefault = readBookIdFromStack(defaultInstance);
            if (fromDefault != null) return fromDefault;
        }
        ResourceLocation itemId = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (OCCULTISM_DICTIONARY_ID.equals(itemId)) {
            return OCCULTISM_DICTIONARY_ID;
        }
        return null;
    }

    private static ResourceLocation readBookIdFromStack(ItemStack stack) {
        if (!stack.hasTag()) return null;
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(NBT_BOOK_ID_KEY)) return null;
        return ResourceLocation.tryParse(tag.getString(NBT_BOOK_ID_KEY));
    }

    public static ItemStack synthesizeStack(ResourceLocation bookId) {
        if (bookId == null) return ItemStack.EMPTY;
        Item item = ItemRefs.resolve(DEFAULT_BOOK_ITEM);
        if (item == null) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(item);
        stack.getOrCreateTag().putString(NBT_BOOK_ID_KEY, bookId.toString());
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
