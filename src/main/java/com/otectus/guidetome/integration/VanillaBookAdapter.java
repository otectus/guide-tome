package com.otectus.guidetome.integration;

import com.mojang.serialization.Codec;
import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.api.NameFormat;
import com.otectus.guidetome.impl.AbsorptionPolicy;
import com.otectus.guidetome.impl.ItemRefs;
import com.otectus.guidetome.impl.UseSimulator;
import com.otectus.guidetome.item.ModDataComponents;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.fml.loading.FMLEnvironment;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Display, open and extraction support for the vanilla book family.
 *
 * <p>Deliberately never claims a stack ambiently ({@link #identify} always returns empty). Vanilla
 * books enter the library only through the deliberate crafting recipe via {@link #keyFor}.
 *
 * <p>On 1.21.1, identity digests are derived canonically from the stack's {@link DataComponentPatch}
 * (excluding Guide Tome's own bookkeeping markers) so distinct written books, books-and-quills,
 * enchanted books, and knowledge books receive stable, deterministic keys regardless of map or
 * component insertion order.
 */
public final class VanillaBookAdapter implements GuideSystemAdapter {

    public static final ResourceLocation SYSTEM_ID = GuideTome.id("vanilla");

    private static final Set<Item> FAMILY = Set.of(
            Items.BOOK, Items.WRITABLE_BOOK, Items.WRITTEN_BOOK, Items.ENCHANTED_BOOK, Items.KNOWLEDGE_BOOK);

    @Override
    public ResourceLocation systemId() {
        return SYSTEM_ID;
    }

    @Override
    public Optional<BookKey> identify(ItemStack stack) {
        return Optional.empty();
    }

    public static Optional<BookKey> keyFor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Optional.empty();
        if (!FAMILY.contains(stack.getItem())) return Optional.empty();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) return Optional.empty();
        String discriminator = discriminatorFor(stack);
        String path = discriminator.isEmpty() ? id.getPath() : id.getPath() + "/" + discriminator;
        ResourceLocation bookId = ResourceLocation.tryBuild(id.getNamespace(), path);
        if (bookId == null) return Optional.empty();
        return Optional.of(new BookKey(SYSTEM_ID, bookId));
    }

    public static boolean isVanillaKey(BookKey key) {
        return key != null && SYSTEM_ID.equals(key.systemId());
    }

    public static ResourceLocation baseItemId(BookKey key) {
        ResourceLocation id = key.bookId();
        String path = id.getPath();
        int slash = path.lastIndexOf('/');
        if (slash > 0) path = path.substring(0, slash);
        return ResourceLocation.tryBuild(id.getNamespace(), path);
    }

    /**
     * Canonical digest of the stack's patched components, or empty when no non-bookkeeping
     * components are present. Guide Tome's own extraction and virtual markers are stripped first so
     * extracting and re-filing a book always hashes back to the original entry.
     */
    private static String discriminatorFor(ItemStack stack) {
        DataComponentPatch patch = stack.getComponentsPatch();
        if (patch.isEmpty()) return "";

        List<String> rendered = new ArrayList<>();
        for (Map.Entry<DataComponentType<?>, Optional<?>> entry : patch.entrySet()) {
            DataComponentType<?> type = entry.getKey();
            if (ModDataComponents.EXTRACTED.isBound() && type == ModDataComponents.EXTRACTED.get()) continue;
            if (ModDataComponents.VIRTUAL.isBound() && type == ModDataComponents.VIRTUAL.get()) continue;

            ResourceLocation typeId = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
            String keyName = typeId != null ? typeId.toString() : String.valueOf(type);
            Optional<?> value = entry.getValue();
            if (value.isEmpty()) {
                rendered.add("!" + keyName);
                continue;
            }
            Object raw = value.get();
            if (type == DataComponents.CUSTOM_DATA && raw instanceof CustomData customData) {
                CompoundTag copy = customData.copyTag();
                copy.remove(AbsorptionPolicy.EXTRACTED_MARKER);
                copy.remove(UseSimulator.VIRTUAL_TAG);
                if (copy.isEmpty()) continue;
                rendered.add(keyName + "=" + canonical(copy));
                continue;
            }
            rendered.add(keyName + "=" + canonicalComponentValue(type, raw));
        }

        if (rendered.isEmpty()) return "";
        Collections.sort(rendered);
        return hash8(String.join(";", rendered));
    }

    @SuppressWarnings("unchecked")
    private static String canonicalComponentValue(DataComponentType<?> type, Object value) {
        if (value instanceof ItemEnchantments enchantments) {
            return canonicalEnchantments(enchantments);
        }
        if (value instanceof CustomData customData) {
            return canonical(customData.copyTag());
        }
        Codec<Object> codec = (Codec<Object>) type.codec();
        if (codec != null) {
            try {
                var encoded = codec.encodeStart(NbtOps.INSTANCE, value).result();
                if (encoded.isPresent()) {
                    return canonical(encoded.get());
                }
            } catch (Throwable ignored) {
                // Fall back below for registry-bound codecs that cannot encode with bare NbtOps.
            }
        }
        return String.valueOf(value);
    }

    private static String canonicalEnchantments(ItemEnchantments enchantments) {
        List<String> parts = new ArrayList<>(enchantments.size());
        for (Object2IntMap.Entry<Holder<Enchantment>> e : enchantments.entrySet()) {
            parts.add(e.getKey().getRegisteredName() + ":" + e.getIntValue());
        }
        parts.sort(Comparator.naturalOrder());
        return "{" + String.join(",", parts) + "}";
    }

    static String canonical(Tag tag) {
        if (tag == null) return "";
        if (tag instanceof CompoundTag compound) {
            List<String> keys = new ArrayList<>(compound.getAllKeys());
            Collections.sort(keys);
            StringBuilder sb = new StringBuilder("{");
            boolean first = true;
            for (String key : keys) {
                if (!first) sb.append(',');
                first = false;
                sb.append(key).append(':').append(canonical(compound.get(key)));
            }
            return sb.append('}').toString();
        }
        if (tag instanceof ListTag list) {
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(canonical(list.get(i)));
            }
            return sb.append(']').toString();
        }
        return tag.toString();
    }

    static String hash8(String canonical) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(8);
            for (int i = 0; i < 4; i++) {
                sb.append(String.format(Locale.ROOT, "%02x", digest[i]));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable; cannot derive a stable book key", e);
        }
    }

    @Override
    public void open(BookKey key, Player clientPlayer) {
        open(key, clientPlayer, ItemStack.EMPTY);
    }

    @Override
    public void open(BookKey key, Player clientPlayer, ItemStack sourceStack) {
        if (!clientPlayer.level().isClientSide) return;
        ItemStack opener = ItemRefs.openerFor(baseItemId(key), sourceStack);
        if (opener.isEmpty() || !(opener.is(Items.WRITTEN_BOOK) || opener.is(Items.WRITABLE_BOOK))) {
            clientPlayer.displayClientMessage(
                    Component.translatable("guidetome.vanilla.not_readable"), false);
            return;
        }
        if (FMLEnvironment.dist.isClient()) {
            com.otectus.guidetome.client.ClientHooks.openVanillaBook(opener);
        }
    }

    @Override
    public void openServer(BookKey key, ServerPlayer serverPlayer) {
        // intentionally empty — vanilla books open strictly client-side
    }

    @Override
    public Component displayName(BookKey key) {
        ItemStack base = ItemRefs.stackOf(baseItemId(key));
        if (!base.isEmpty()) return base.getHoverName();
        return Component.literal(NameFormat.titleCase(key.bookId().getPath()));
    }

    @Override
    public Component displayName(BookKey key, ItemStack sourceStack) {
        if (sourceStack != null && !sourceStack.isEmpty()) return sourceStack.getHoverName();
        return displayName(key);
    }

    @Override
    public ItemStack displayIcon(BookKey key) {
        return ItemRefs.stackOf(baseItemId(key));
    }

    @Override
    public ItemStack displayIcon(BookKey key, ItemStack sourceStack) {
        if (sourceStack != null && !sourceStack.isEmpty()) return sourceStack;
        return displayIcon(key);
    }
}
