package com.otectus.guidetome.integration.patchouli;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.api.NameFormat;
import com.otectus.guidetome.impl.ItemRefs;
import com.otectus.guidetome.impl.UseSimulator;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Reflective Patchouli adapter for Minecraft 1.21.1 NeoForge.
 *
 * <p>Identifies both flavors of Patchouli books:
 * <ol>
 *   <li>Generic {@code patchouli:guide_book} stacks carrying the {@code patchouli:book}
 *       {@link DataComponentType} ({@code PatchouliDataComponents.BOOK}, verified on Patchouli
 *       1.21.1-93-NEOFORGE), with a legacy {@code custom_data} fallback.</li>
 *   <li>Custom book items (Patchouli books declared with {@code "dont_generate_book": true} /
 *       {@code "custom_book_item"}, e.g. Botania's Lexica Botania, Immersive Brewing's Brewer's
 *       Notebook, Immersive Smithing's Smithing Guide, Immersive Jewelry's Jeweler's Handbook)
 *       indexed via {@code BookRegistry.INSTANCE.books}.</li>
 * </ol>
 */
public class PatchouliGuideAdapter implements GuideSystemAdapter {

    public static final ResourceLocation SYSTEM_ID = GuideTome.id("patchouli");
    public static final ResourceLocation GUIDE_BOOK_ITEM =
            ResourceLocation.fromNamespaceAndPath("patchouli", "guide_book");
    public static final ResourceLocation BOOK_COMPONENT_ID =
            ResourceLocation.fromNamespaceAndPath("patchouli", "book");
    public static final String NBT_BOOK_KEY = "patchouli:book";

    private static Object API_INSTANCE;
    private static Method OPEN_BOOK_GUI_CLIENT;
    private static Method OPEN_BOOK_GUI_SERVER;
    private static Method GET_BOOK_STACK;
    private static Object BOOK_REGISTRY_INSTANCE;
    private static Field BOOK_REGISTRY_BOOKS;
    private static Field BOOK_NAME_FIELD;
    private static Method BOOK_GET_ITEM_METHOD;
    private static DataComponentType<?> BOOK_COMPONENT_REFLECTED;
    private static boolean AVAILABLE;

    private static volatile Map<Item, BookKey> CUSTOM_ITEM_MAP;

    /** How a book's UI is reached for one open. */
    public enum OpenStrategy {
        /** Hand the book id to Patchouli; nothing else runs. */
        PATCHOULI_DIRECT,
        /** Replay the book item's own {@code use()} so the item's side effects fire. */
        NATIVE_ITEM_USE
    }

    /** Resolved open plan; {@code opener} is {@link ItemStack#EMPTY} for {@link OpenStrategy#PATCHOULI_DIRECT}. */
    public record OpenPlan(OpenStrategy strategy, ItemStack opener) {}

    public static boolean isAvailable() {
        return AVAILABLE;
    }

    public static void tryInit() {
        try {
            Class<?> apiCls = Class.forName("vazkii.patchouli.api.PatchouliAPI");
            Method getInstance = apiCls.getMethod("get");
            API_INSTANCE = getInstance.invoke(null);
            Class<?> ifaceCls;
            try {
                ifaceCls = Class.forName("vazkii.patchouli.api.PatchouliAPI$IPatchouliAPI");
            } catch (ClassNotFoundException e) {
                ifaceCls = Class.forName("vazkii.patchouli.api.IPatchouliAPI");
            }
            try {
                OPEN_BOOK_GUI_CLIENT = ifaceCls.getMethod("openBookGUI", ResourceLocation.class);
            } catch (NoSuchMethodException ignored) {
                OPEN_BOOK_GUI_CLIENT = null;
            }
            try {
                OPEN_BOOK_GUI_SERVER = ifaceCls.getMethod("openBookGUI",
                        ServerPlayer.class, ResourceLocation.class);
            } catch (NoSuchMethodException ignored) {
                OPEN_BOOK_GUI_SERVER = null;
            }
            try {
                GET_BOOK_STACK = ifaceCls.getMethod("getBookStack", ResourceLocation.class);
            } catch (NoSuchMethodException ignored) {
                GET_BOOK_STACK = null;
            }

            try {
                Class<?> componentsCls = Class.forName("vazkii.patchouli.common.item.PatchouliDataComponents");
                Object comp = componentsCls.getField("BOOK").get(null);
                if (comp instanceof DataComponentType<?> dct) {
                    BOOK_COMPONENT_REFLECTED = dct;
                }
            } catch (Throwable ignored) {
                BOOK_COMPONENT_REFLECTED = null;
            }

            try {
                Class<?> bookRegistryCls = Class.forName("vazkii.patchouli.common.book.BookRegistry");
                BOOK_REGISTRY_INSTANCE = bookRegistryCls.getField("INSTANCE").get(null);
                BOOK_REGISTRY_BOOKS = bookRegistryCls.getField("books");
                Class<?> bookCls = Class.forName("vazkii.patchouli.common.book.Book");
                BOOK_NAME_FIELD = bookCls.getField("name");
                BOOK_GET_ITEM_METHOD = bookCls.getMethod("getBookItem");
            } catch (Throwable t) {
                GuideTome.LOGGER.warn(
                        "Patchouli present but BookRegistry reflection failed — custom book items and titles will use fallbacks",
                        t);
                BOOK_REGISTRY_INSTANCE = null;
                BOOK_REGISTRY_BOOKS = null;
                BOOK_NAME_FIELD = null;
                BOOK_GET_ITEM_METHOD = null;
            }

            AVAILABLE = true;
        } catch (ClassNotFoundException cnf) {
            AVAILABLE = false;
            GuideTome.LOGGER.info("Patchouli not present — skipping integration");
        } catch (Throwable t) {
            AVAILABLE = false;
            GuideTome.LOGGER.warn("Patchouli integration init failed", t);
        }
    }

    public static void invalidateCustomItemMap() {
        CUSTOM_ITEM_MAP = null;
    }

    public static void prewarmCustomItemMap() {
        if (!AVAILABLE || BOOK_REGISTRY_INSTANCE == null || BOOK_GET_ITEM_METHOD == null) return;
        customItemMap();
    }

    @Override
    public ResourceLocation systemId() {
        return SYSTEM_ID;
    }

    @Override
    public Optional<BookKey> identify(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Optional.empty();

        ResourceLocation bookId = readBookComponent(stack);
        if (bookId != null) {
            return Optional.of(new BookKey(SYSTEM_ID, bookId));
        }

        // Legacy custom_data fallback if a pack/command attached "patchouli:book" in custom_data.
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null && customData.contains(NBT_BOOK_KEY)) {
            CompoundTag tag = customData.copyTag();
            ResourceLocation parsed = ResourceLocation.tryParse(tag.getString(NBT_BOOK_KEY));
            if (parsed != null) {
                return Optional.of(new BookKey(SYSTEM_ID, parsed));
            }
        }

        if (!AVAILABLE || BOOK_REGISTRY_INSTANCE == null || BOOK_GET_ITEM_METHOD == null) {
            return Optional.empty();
        }

        Map<Item, BookKey> map = customItemMap();
        BookKey key = map.get(stack.getItem());
        return key == null ? Optional.empty() : Optional.of(key);
    }

    private static ResourceLocation readBookComponent(ItemStack stack) {
        DataComponentType<?> type = BOOK_COMPONENT_REFLECTED;
        if (type == null && BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(BOOK_COMPONENT_ID)) {
            type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(BOOK_COMPONENT_ID);
        }
        if (type == null) return null;
        Object val = stack.get(type);
        return val instanceof ResourceLocation rl ? rl : null;
    }

    private static Map<Item, BookKey> customItemMap() {
        Map<Item, BookKey> cached = CUSTOM_ITEM_MAP;
        if (cached != null) return cached;
        synchronized (PatchouliGuideAdapter.class) {
            cached = CUSTOM_ITEM_MAP;
            if (cached != null) return cached;
            cached = buildCustomItemMap();
            CUSTOM_ITEM_MAP = cached;
            return cached;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<Item, BookKey> buildCustomItemMap() {
        Map<Item, BookKey> result = new HashMap<>();
        Item genericBook = ItemRefs.resolve(GUIDE_BOOK_ITEM);
        int totalBooks = 0;
        int skippedGeneric = 0;
        int skippedError = 0;
        try {
            Map<ResourceLocation, ?> books =
                    (Map<ResourceLocation, ?>) BOOK_REGISTRY_BOOKS.get(BOOK_REGISTRY_INSTANCE);
            if (books == null) {
                GuideTome.LOGGER.warn("Patchouli: BookRegistry.books is null when building custom-item map");
                return result;
            }
            totalBooks = books.size();
            for (Map.Entry<ResourceLocation, ?> entry : books.entrySet()) {
                ResourceLocation id = entry.getKey();
                Object bookObj = entry.getValue();
                if (bookObj == null) {
                    skippedError++;
                    continue;
                }
                try {
                    Object bookStackObj = BOOK_GET_ITEM_METHOD.invoke(bookObj);
                    if (!(bookStackObj instanceof ItemStack bookStack) || bookStack.isEmpty()) {
                        GuideTome.LOGGER.warn("Patchouli: book {} produced empty stack, skipping", id);
                        skippedError++;
                        continue;
                    }
                    Item item = bookStack.getItem();
                    if (item == genericBook) {
                        skippedGeneric++;
                        continue;
                    }
                    result.put(item, new BookKey(SYSTEM_ID, id));
                    GuideTome.LOGGER.info("Patchouli: mapped custom book item {} -> {}",
                            BuiltInRegistries.ITEM.getKey(item), id);
                } catch (Throwable perBook) {
                    GuideTome.LOGGER.warn("Patchouli: failed to resolve stack for book {}", id, perBook);
                    skippedError++;
                }
            }
        } catch (Throwable t) {
            GuideTome.LOGGER.warn("Patchouli: failed to build custom-item map", t);
        }
        GuideTome.LOGGER.info("Patchouli: indexed {} custom book item(s) out of {} total books ({} generic, {} errors)",
                result.size(), totalBooks, skippedGeneric, skippedError);
        return result;
    }

    public OpenPlan describeOpen(BookKey key, ItemStack retained) {
        Item genericBook = ItemRefs.resolve(GUIDE_BOOK_ITEM);
        return resolveNativeOpener(key, retained, this::identify,
                        PatchouliGuideAdapter::canonicalStack,
                        stack -> genericBook != null && stack.getItem() == genericBook)
                .map(opener -> new OpenPlan(OpenStrategy.NATIVE_ITEM_USE, opener))
                .orElseGet(() -> new OpenPlan(OpenStrategy.PATCHOULI_DIRECT, ItemStack.EMPTY));
    }

    static Optional<ItemStack> resolveNativeOpener(BookKey key, ItemStack retained,
                                                   Function<ItemStack, Optional<BookKey>> identify,
                                                   Function<ResourceLocation, ItemStack> canonical,
                                                   Predicate<ItemStack> isGeneric) {
        ItemStack candidate = null;
        if (retained != null && !retained.isEmpty()
                && identify.apply(retained).filter(key::equals).isPresent()) {
            candidate = retained.copyWithCount(1);
        } else {
            ItemStack fromPatchouli = canonical.apply(key.bookId());
            if (fromPatchouli != null && !fromPatchouli.isEmpty()
                    && identify.apply(fromPatchouli).filter(key::equals).isPresent()) {
                candidate = fromPatchouli.copyWithCount(1);
            }
        }
        if (candidate == null) return Optional.empty();
        if (isGeneric.test(candidate)) return Optional.empty();
        return Optional.of(candidate);
    }

    private static ItemStack canonicalStack(ResourceLocation bookId) {
        if (!AVAILABLE || GET_BOOK_STACK == null) return ItemStack.EMPTY;
        try {
            Object result = GET_BOOK_STACK.invoke(API_INSTANCE, bookId);
            if (result instanceof ItemStack s && !s.isEmpty()) return s.copy();
        } catch (Throwable t) {
            GuideTome.LOGGER.warn("Patchouli: getBookStack failed for {}", bookId, t);
        }
        return ItemStack.EMPTY;
    }

    @Override
    public void open(BookKey key, Player clientPlayer) {
        open(key, clientPlayer, ItemStack.EMPTY);
    }

    @Override
    public void open(BookKey key, Player clientPlayer, ItemStack retained) {
        OpenPlan plan = describeOpen(key, retained);
        if (plan.strategy() == OpenStrategy.NATIVE_ITEM_USE) {
            UseSimulator.simulateClientUse(plan.opener(), clientPlayer);
            return;
        }
        openDirect(key, clientPlayer);
    }

    private void openDirect(BookKey key, Player clientPlayer) {
        if (!AVAILABLE) {
            clientPlayer.displayClientMessage(
                    Component.translatable("guidetome.patchouli_missing"), false);
            return;
        }
        Method target = OPEN_BOOK_GUI_CLIENT != null ? OPEN_BOOK_GUI_CLIENT : OPEN_BOOK_GUI_SERVER;
        if (target == null) {
            clientPlayer.displayClientMessage(
                    Component.translatable("guidetome.patchouli_missing"), false);
            return;
        }
        try {
            if (target.getParameterCount() == 1) {
                target.invoke(API_INSTANCE, key.bookId());
            } else {
                target.invoke(API_INSTANCE, clientPlayer, key.bookId());
            }
        } catch (Throwable t) {
            GuideTome.LOGGER.warn("Failed to open Patchouli book {}", key, t);
            clientPlayer.displayClientMessage(
                    Component.translatable("guidetome.open_failed", key.bookId().toString()), false);
        }
    }

    @Override
    public void openServer(BookKey key, ServerPlayer serverPlayer) {
        openServer(key, serverPlayer, ItemStack.EMPTY);
    }

    @Override
    public void openServer(BookKey key, ServerPlayer serverPlayer, ItemStack sourceStack) {
        OpenPlan plan = describeOpen(key, sourceStack);
        if (plan.strategy() == OpenStrategy.NATIVE_ITEM_USE) {
            UseSimulator.simulateServerUse(plan.opener(), serverPlayer);
        }
    }

    @Override
    public Component displayName(BookKey key) {
        if (AVAILABLE && BOOK_REGISTRY_INSTANCE != null && BOOK_NAME_FIELD != null) {
            try {
                @SuppressWarnings("unchecked")
                Map<ResourceLocation, ?> books =
                        (Map<ResourceLocation, ?>) BOOK_REGISTRY_BOOKS.get(BOOK_REGISTRY_INSTANCE);
                Object book = books == null ? null : books.get(key.bookId());
                if (book != null) {
                    Object nameObj = BOOK_NAME_FIELD.get(book);
                    if (nameObj instanceof String raw && !raw.isEmpty()) {
                        return Component.translatable(raw);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return Component.literal(NameFormat.titleCase(key.bookId().getPath()));
    }

    @Override
    public ItemStack displayIcon(BookKey key) {
        if (AVAILABLE && GET_BOOK_STACK != null) {
            try {
                Object result = GET_BOOK_STACK.invoke(API_INSTANCE, key.bookId());
                if (result instanceof ItemStack s && !s.isEmpty()) return s.copy();
            } catch (Throwable t) {
                GuideTome.LOGGER.warn("Patchouli: getBookStack failed for {}", key, t);
            }
        }
        return ItemRefs.stackOf(GUIDE_BOOK_ITEM);
    }
}
