package com.otectus.guidetome.integration.patchouli;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideSystemAdapter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Reflective Patchouli adapter. Avoids a compile-time dependency on Patchouli;
 * every call into Patchouli's API goes through Method handles cached at init.
 * If Patchouli is not installed, {@link #isAvailable()} returns false and the
 * adapter is never registered by {@link PatchouliIntegration}.
 *
 * Identifies two flavors of Patchouli books:
 *   (1) Generic {@code patchouli:guide_book} stacks with NBT {@code patchouli:book}
 *       set to the book's ResourceLocation — handled via the NBT fast-path.
 *   (2) Custom book items (Patchouli books declared with {@code "noBook": true},
 *       e.g. Botania's lexicon, Ars Nouveau's worn notebook) — handled via a
 *       lazily-built Item→BookKey map derived from
 *       {@code vazkii.patchouli.common.book.BookRegistry.INSTANCE.books}.
 *
 * The custom-item map is invalidated on datapack reload by
 * {@link PatchouliReloadHandler}.
 *
 * Opening uses one of two strategies (see {@link #describeOpen}): a generic book, or one this
 * adapter cannot match back to a real item, is opened straight through Patchouli's API, while a
 * custom book item is opened by replaying that item's own right-click so its side effects (first-use
 * advancements, sounds) fire exactly as they would in the hand. Client and server pick the same
 * strategy because they see the same synced retained stack and Patchouli's book registry is loaded
 * on both sides; a stale client cache costs at most a GUI replaced by the server's, never a second
 * advancement.
 */
public class PatchouliGuideAdapter implements GuideSystemAdapter {

    public static final ResourceLocation SYSTEM_ID = new ResourceLocation(GuideTome.MOD_ID, "patchouli");
    public static final ResourceLocation GUIDE_BOOK_ITEM = new ResourceLocation("patchouli", "guide_book");
    public static final String NBT_BOOK_KEY = "patchouli:book";

    private static Object API_INSTANCE;
    private static Method OPEN_BOOK_GUI_CLIENT;
    private static Method OPEN_BOOK_GUI_SERVER;
    private static Method GET_BOOK_STACK;
    private static Object BOOK_REGISTRY_INSTANCE;
    private static java.lang.reflect.Field BOOK_REGISTRY_BOOKS;
    private static java.lang.reflect.Field BOOK_NAME_FIELD;
    private static Method BOOK_GET_ITEM_METHOD;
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
            // IPatchouliAPI is a nested interface inside PatchouliAPI, not a top-level class.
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
                        Class.forName("net.minecraft.server.level.ServerPlayer"),
                        ResourceLocation.class);
            } catch (NoSuchMethodException ignored) {
                OPEN_BOOK_GUI_SERVER = null;
            }
            try {
                GET_BOOK_STACK = ifaceCls.getMethod("getBookStack", ResourceLocation.class);
            } catch (NoSuchMethodException ignored) {
                GET_BOOK_STACK = null;
            }

            try {
                Class<?> bookRegistryCls = Class.forName("vazkii.patchouli.common.book.BookRegistry");
                BOOK_REGISTRY_INSTANCE = bookRegistryCls.getField("INSTANCE").get(null);
                BOOK_REGISTRY_BOOKS = bookRegistryCls.getField("books");
                Class<?> bookCls = Class.forName("vazkii.patchouli.common.book.Book");
                BOOK_NAME_FIELD = bookCls.getField("name");
                BOOK_GET_ITEM_METHOD = bookCls.getMethod("getBookItem");
            } catch (Throwable t) {
                GuideTome.LOGGER.warn("Patchouli present but BookRegistry reflection failed — custom book items and titles will use fallbacks", t);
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

        CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains(NBT_BOOK_KEY)) {
            try {
                ResourceLocation bookId = new ResourceLocation(tag.getString(NBT_BOOK_KEY));
                return Optional.of(new BookKey(SYSTEM_ID, bookId));
            } catch (Exception ignored) {
            }
        }

        if (!AVAILABLE || BOOK_REGISTRY_INSTANCE == null || BOOK_GET_ITEM_METHOD == null) {
            return Optional.empty();
        }

        Map<Item, BookKey> map = customItemMap();
        BookKey key = map.get(stack.getItem());
        return key == null ? Optional.empty() : Optional.of(key);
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
        Item genericBook = ForgeRegistries.ITEMS.getValue(GUIDE_BOOK_ITEM);
        int totalBooks = 0;
        int skippedGeneric = 0;
        int skippedError = 0;
        try {
            Map<ResourceLocation, ?> books = (Map<ResourceLocation, ?>) BOOK_REGISTRY_BOOKS.get(BOOK_REGISTRY_INSTANCE);
            if (books == null) {
                GuideTome.LOGGER.warn("Patchouli: BookRegistry.books is null when building custom-item map");
                return result;
            }
            totalBooks = books.size();
            for (Map.Entry<ResourceLocation, ?> entry : books.entrySet()) {
                ResourceLocation id = entry.getKey();
                Object bookObj = entry.getValue();
                if (bookObj == null) { skippedError++; continue; }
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
                    GuideTome.LOGGER.info("Patchouli: mapped custom book item {} → {}",
                            ForgeRegistries.ITEMS.getKey(item), id);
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

    /**
     * Decides how {@code key} should be opened. A retained stack this adapter identifies back to the
     * same key wins; otherwise Patchouli's own stack for the book is tried, again only if it
     * identifies back to the same key. Either way the generic {@code patchouli:guide_book} item is
     * rejected: replaying its {@code use()} would only open the same GUI twice.
     */
    public OpenPlan describeOpen(BookKey key, ItemStack retained) {
        Item genericBook = ForgeRegistries.ITEMS.getValue(GUIDE_BOOK_ITEM);
        return resolveNativeOpener(key, retained, this::identify,
                        PatchouliGuideAdapter::canonicalStack,
                        stack -> genericBook != null && stack.getItem() == genericBook)
                .map(opener -> new OpenPlan(OpenStrategy.NATIVE_ITEM_USE, opener))
                .orElseGet(() -> new OpenPlan(OpenStrategy.PATCHOULI_DIRECT, ItemStack.EMPTY));
    }

    /**
     * Pure resolution of the opener stack, with every lookup injected so it can be tested without
     * Patchouli. A book id is never resolved against the item registry: only a stack that identifies
     * back to {@code key} through this adapter is ever accepted.
     */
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

    /** Patchouli's own stack for a book id, copied as in {@link #displayIcon}; EMPTY on any failure. */
    private static ItemStack canonicalStack(ResourceLocation bookId) {
        if (!AVAILABLE || GET_BOOK_STACK == null) return ItemStack.EMPTY;
        try {
            Object result = GET_BOOK_STACK.invoke(API_INSTANCE, bookId);
            // Copy: Patchouli owns the returned stack and the simulated use must not mutate it.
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
            com.otectus.guidetome.impl.UseSimulator.simulateClientUse(plan.opener(), clientPlayer);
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
        // The screen runs client-side with a LocalPlayer; Patchouli's 1-arg openBookGUI
        // is the client entry point. The 2-arg server variant would reject a LocalPlayer.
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

    /**
     * Direct opening happens entirely client-side, so there is nothing for the server to do; the
     * inherited default is not used because it would resolve a <em>book</em> id against the item
     * registry (e.g. {@code botania:lexicon} is both a book id and a real item) and replay an
     * unrelated item. Native use is only ever run on a stack this adapter itself identified back to
     * the same key, so that danger cannot occur here.
     */
    @Override
    public void openServer(BookKey key, net.minecraft.server.level.ServerPlayer serverPlayer) {
        openServer(key, serverPlayer, ItemStack.EMPTY);
    }

    @Override
    public void openServer(BookKey key, net.minecraft.server.level.ServerPlayer serverPlayer,
                           ItemStack sourceStack) {
        OpenPlan plan = describeOpen(key, sourceStack);
        if (plan.strategy() == OpenStrategy.NATIVE_ITEM_USE) {
            com.otectus.guidetome.impl.UseSimulator.simulateServerUse(plan.opener(), serverPlayer);
        }
        // PATCHOULI_DIRECT: the client opens the GUI itself, no server action.
    }

    @Override
    public Component displayName(BookKey key) {
        if (AVAILABLE && BOOK_REGISTRY_INSTANCE != null && BOOK_NAME_FIELD != null) {
            try {
                @SuppressWarnings("unchecked")
                Map<ResourceLocation, ?> books = (Map<ResourceLocation, ?>) BOOK_REGISTRY_BOOKS.get(BOOK_REGISTRY_INSTANCE);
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
        return Component.literal(com.otectus.guidetome.api.NameFormat.titleCase(key.bookId().getPath()));
    }

    @Override
    public ItemStack displayIcon(BookKey key) {
        if (AVAILABLE && GET_BOOK_STACK != null) {
            try {
                Object result = GET_BOOK_STACK.invoke(API_INSTANCE, key.bookId());
                // Copy: Patchouli owns the returned stack and the UI must not mutate it.
                if (result instanceof ItemStack s && !s.isEmpty()) return s.copy();
            } catch (Throwable t) {
                GuideTome.LOGGER.warn("Patchouli: getBookStack failed for {}", key, t);
            }
        }
        return com.otectus.guidetome.impl.ItemRefs.stackOf(GUIDE_BOOK_ITEM);
    }
}
