package com.otectus.guidetome;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.enchantment.Enchantment;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Shared 1.21.1 test helpers: project-root path resolution under ModDevGradle's {@code unitTest}
 * runner, {@link HolderLookup.Provider} backed by built-in registries, standalone enchantment
 * holders, and component builders for written books and custom data.
 */
public final class TestFixtures {

    private static final Path PROJECT_ROOT = Paths.get(
            System.getProperty("guidetome.projectDir", System.getProperty("user.dir", ".")));

    private TestFixtures() {}

    public static Path projectPath(String first, String... more) {
        return PROJECT_ROOT.resolve(Paths.get(first, more));
    }

    public static HolderLookup.Provider registries() {
        return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    public static RegistryAccess.Frozen registryAccess() {
        return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    /** Standalone bound reference holder preserving the enchantment's registered ResourceKey name. */
    public static Holder<Enchantment> enchantment(ResourceKey<Enchantment> key) {
        Enchantment stub = new Enchantment(
                Component.literal(key.location().toString()),
                Enchantment.definition(
                        HolderSet.direct(), 1, 5,
                        Enchantment.constantCost(1), Enchantment.constantCost(10), 1,
                        EquipmentSlotGroup.ANY),
                HolderSet.direct(),
                DataComponentMap.EMPTY);
        return new BoundReference<>(key, stub);
    }

    private static final class BoundReference<T> extends Holder.Reference<T> {
        BoundReference(ResourceKey<T> key, T value) {
            super(Type.STAND_ALONE, null, key, value);
        }
    }

    public static void putCustomData(ItemStack stack, Consumer<CompoundTag> editor) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, editor);
    }

    public static CompoundTag customData(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    public static ItemStack writtenBook(String title, String author, String... pages) {
        ItemStack stack = new ItemStack(Items.WRITTEN_BOOK);
        List<Filterable<Component>> pageList = new ArrayList<>(pages.length);
        for (String page : pages) {
            pageList.add(Filterable.passThrough(Component.literal(page)));
        }
        stack.set(DataComponents.WRITTEN_BOOK_CONTENT,
                new WrittenBookContent(Filterable.passThrough(title), author, 0, pageList, true));
        return stack;
    }
}
