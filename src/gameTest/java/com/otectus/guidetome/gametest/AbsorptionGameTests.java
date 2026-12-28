package com.otectus.guidetome.gametest;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.mojang.authlib.GameProfile;
import com.otectus.guidetome.GuideTomeConfig;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.api.GuideTomeAPI;
import com.otectus.guidetome.api.IGuideTomeData;
import com.otectus.guidetome.capability.GuideTomeCapabilities;
import com.otectus.guidetome.event.AbsorptionHandler;
import com.otectus.guidetome.event.ServerTickHandler;
import com.otectus.guidetome.impl.AbsorptionPolicy;
import com.otectus.guidetome.impl.AdapterRegistry;
import com.otectus.guidetome.impl.BookCopy;
import com.otectus.guidetome.impl.BookExtraction;
import com.otectus.guidetome.impl.FunctionalItemDetector;
import com.otectus.guidetome.integration.ModTags;
import com.otectus.guidetome.item.ModItems;
import com.otectus.guidetome.recipe.TomeAbsorbRecipe;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Runs real transformed Forge menus, capabilities, event subscribers and inventory mutations. */
@GameTestHolder("guidetome")
@PrefixGameTestTemplate(false)
public final class AbsorptionGameTests {
    private static CommentedConfig originalConfig;
    private static final ResourceLocation SYSTEM = new ResourceLocation("guidetome", "runtime_test");
    private static final BookKey KEY = new BookKey(SYSTEM, new ResourceLocation("minecraft", "paper"));
    private static final GuideSystemAdapter PAPER = new GuideSystemAdapter() {
        @Override public ResourceLocation systemId() { return SYSTEM; }
        @Override public Optional<BookKey> identify(ItemStack stack) {
            return stack.is(Items.PAPER) ? Optional.of(KEY) : Optional.empty();
        }
        @Override public void open(BookKey key, Player player) {}
    };

    @BeforeBatch(batch = "defaultBatch")
    public static void useInMemoryConfig(ServerLevel level) throws ReflectiveOperationException {
        // ConfigValue.set writes through an autosaving file in a normal server. Runtime test
        // matrices deliberately toggle settings quickly; keep those writes away from its watcher.
        var field = ForgeConfigSpec.class.getDeclaredField("childConfig");
        field.setAccessible(true);
        originalConfig = (CommentedConfig) field.get(GuideTomeConfig.COMMON_SPEC);
        CommentedConfig memory = CommentedConfig.inMemory();
        GuideTomeConfig.COMMON_SPEC.correct(memory);
        GuideTomeConfig.COMMON_SPEC.setConfig(memory);
    }

    @AfterBatch(batch = "defaultBatch")
    public static void restoreConfig(ServerLevel level) {
        GuideTomeConfig.COMMON_SPEC.setConfig(originalConfig);
    }

    @GameTest(template = "absorption_empty")
    public static void allApotheosisTomesAreProtectedEvenWithAnAllowTag(GameTestHelper h) {
        try (Fixture f = new Fixture(h)) {
            for (String path : AbsorptionSafetyFixtures.APOTHEOSIS_TOMES) {
                ItemStack tome = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("apotheosis", path)), 8);
                h.assertTrue(!tome.isEmpty() && tome.is(ModTags.Items.GUIDE_BOOKS), "missing registered/tagged test tome " + path);
                h.assertTrue(FunctionalItemDetector.evaluate(tome).reason() == FunctionalItemDetector.Reason.APOTHEOSIS_TOME,
                        "blank functional tome escaped global classification: " + path);
                h.assertTrue(GuideTomeAPI.identify(tome).isEmpty(), "allow tag bypassed protection: " + path);
                AbsorptionPolicy.markExtracted(tome);
                h.assertTrue(AdapterRegistry.get().identifyForExplicitAction(tome).isEmpty(), "explicit action bypassed protection");
                f.player.getInventory().items.set(0, tome);
                ServerTickHandler.sweep(f.player);
                h.assertTrue(tome.getCount() == 8, "protected tome stack consumed");
            }
        }
        h.succeed();
    }

    @GameTest(template = "absorption_empty", timeoutTicks = 200)
    public static void craftingQuickMoveChargesInputsAndConservesBooks(GameTestHelper h) {
        for (boolean table : new boolean[]{false, true}) {
            for (int output : new int[]{1, 8}) {
                for (boolean owned : new boolean[]{false, true}) {
                    for (boolean legacyFlag : new boolean[]{false, true}) {
                        for (boolean full : new boolean[]{false, true}) {
                            try (Fixture f = new Fixture(h)) {
                                GuideTomeConfig.COMMON.absorbWholeStack.set(legacyFlag);
                                if (owned) f.data.unlockBook(KEY, new ItemStack(Items.PAPER));
                                if (full) f.fillInventory();
                                AbstractContainerMenu menu = f.crafting(table);
                                menu.getSlot(1).set(new ItemStack(output == 1 ? Items.DIRT : Items.COBBLESTONE, 2));
                                h.assertTrue(menu.getSlot(0).getItem().getCount() == output, "fixture recipe missing");
                                ItemStack moved = menu.quickMoveStack(f.player, 0);
                                h.assertTrue(menu.getSlot(1).getItem().getCount() == (full ? 2 : 1),
                                        "quick-move must charge exactly one ingredient iff output moved");
                                h.assertTrue(moved.isEmpty() == full, "quick-move result disagrees with capacity");
                                h.assertTrue(f.data.hasBook(KEY) == owned, "craft event unlocked a detached output");
                                f.endTick();
                                int expectedPhysical = full ? 0 : output - (owned ? 0 : 1);
                                h.assertTrue(f.paperCount() == expectedPhysical, "crafted physical count changed incorrectly");
                                h.assertTrue(f.retainedCount() == (owned || !full ? 1 : 0), "wrong retained count");
                                f.endTick();
                                ServerTickHandler.sweep(f.player);
                                h.assertTrue(f.paperCount() == expectedPhysical, "later sweep ate a duplicate");
                            }
                        }
                    }
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = "absorption_empty", timeoutTicks = 100)
    public static void furnaceQuickMoveConservesPhysicalAndRetainedBooks(GameTestHelper h) {
        for (int count : new int[]{1, 8}) {
            for (boolean owned : new boolean[]{false, true}) {
                try (Fixture f = new Fixture(h)) {
                    if (owned) f.data.unlockBook(KEY, new ItemStack(Items.PAPER));
                    SimpleContainer furnace = new SimpleContainer(3);
                    furnace.setItem(2, new ItemStack(Items.PAPER, count));
                    FurnaceMenu menu = new FurnaceMenu(2, f.player.getInventory(), furnace, new SimpleContainerData(4));
                    f.player.containerMenu = menu;
                    menu.quickMoveStack(f.player, 2);
                    h.assertTrue(furnace.getItem(2).isEmpty(), "smelted result did not move");
                    h.assertTrue(f.data.hasBook(KEY) == owned, "smelt event stored a detached copy");
                    f.endTick();
                    h.assertTrue(f.paperCount() == count - (owned ? 0 : 1), "smelted output not conserved");
                    h.assertTrue(f.retainedCount() == 1, "smelted retained count");
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = "absorption_empty")
    public static void notificationsLeaveDetachedStacksAloneAndDeferCursorAbsorption(GameTestHelper h) {
        try (Fixture f = new Fixture(h)) {
            ItemStack detached = paperWithData(8);
            ItemStack before = detached.copy();
            MinecraftForge.EVENT_BUS.post(new PlayerEvent.ItemCraftedEvent(f.player, detached, new SimpleContainer(4)));
            MinecraftForge.EVENT_BUS.post(new PlayerEvent.ItemSmeltedEvent(f.player, detached));
            h.assertTrue(ItemStack.matches(before, detached), "notification mutated event-owned output");
            h.assertTrue(!f.data.hasBook(KEY), "notification stored an item before ownership was established");
            f.player.containerMenu.setCarried(paperWithData(8));
            f.endTick();
            h.assertTrue(f.player.containerMenu.getCarried().getCount() == 7, "cursor did not lose exactly one");
            h.assertTrue(f.retainedCount() == 1, "cursor did not retain one");
            h.assertTrue(f.data.getBookStack(KEY).getTag().getString("edition").equals("original"), "retained NBT lost");
            h.assertTrue(f.player.containerMenu.getCarried().getTag().getString("edition").equals("original"), "cursor NBT lost");
        }
        h.succeed();
    }

    @GameTest(template = "absorption_empty")
    public static void pickupAndOffhandSweepsConsumeOnlyOneNewBook(GameTestHelper h) {
        for (boolean legacyFlag : new boolean[]{true, false}) {
            try (Fixture f = new Fixture(h)) {
                GuideTomeConfig.COMMON.absorbWholeStack.set(legacyFlag);
                ItemEntity item = new ItemEntity(h.getLevel(), f.player.getX(), f.player.getY(), f.player.getZ(), paperWithData(8));
                EntityItemPickupEvent pickup = new EntityItemPickupEvent(f.player, item);
                MinecraftForge.EVENT_BUS.post(pickup);
                h.assertTrue(!pickup.isCanceled() && item.getItem().getCount() == 7, "pickup destroyed extra copies");
                h.assertTrue(f.retainedCount() == 1, "pickup retained count");
                f.player.getInventory().offhand.set(0, item.getItem());
                for (int i = 0; i < 3; i++) ServerTickHandler.sweep(f.player);
                h.assertTrue(f.player.getOffhandItem().getCount() == 7, "offhand sweep ate duplicate books");
                ItemStack extracted = BookExtraction.materialize(f.data, KEY);
                AbsorptionPolicy.markExtracted(extracted);
                f.data.lockBook(KEY);
                f.player.getInventory().offhand.set(0, extracted);
                ServerTickHandler.sweep(f.player);
                h.assertTrue(!f.data.hasBook(KEY) && f.player.getOffhandItem().getCount() == 1,
                        "extracted book was automatically reabsorbed");
            }
        }
        h.succeed();
    }

    @GameTest(template = "absorption_empty")
    public static void explicitRecipeReturnsDuplicatesAndFailedStoresWithoutDelivery(GameTestHelper h) {
        for (boolean failed : new boolean[]{false, true}) {
            for (int count : new int[]{1, 8}) {
                try (Fixture f = new Fixture(h)) {
                    if (!failed) f.data.unlockBook(KEY, paperWithData(1));
                    f.fillInventory();
                    AbstractContainerMenu menu = f.crafting(true);
                    menu.getSlot(1).set(new ItemStack(ModItems.GUIDE_TOME.get()));
                    ItemStack source = paperWithData(count);
                    AbsorptionPolicy.markExtracted(source);
                    ItemStack expected = source.copy();
                    menu.getSlot(2).set(source);
                    h.assertTrue(menu.getSlot(0).hasItem(), "explicit recipe missing");
                    if (failed) f.player.invalidateCaps();
                    CancelDrops cancel = new CancelDrops();
                    MinecraftForge.EVENT_BUS.register(cancel);
                    try {
                        menu.clicked(0, 0, ClickType.PICKUP, f.player);
                    } finally {
                        MinecraftForge.EVENT_BUS.unregister(cancel);
                    }
                    h.assertTrue(menu.getCarried().is(ModItems.GUIDE_TOME.get()), "tome result missing");
                    h.assertTrue(menu.getSlot(1).getItem().isEmpty(), "input tome duplicated");
                    h.assertTrue(ItemStack.matches(menu.getSlot(2).getItem(), expected),
                            "duplicate/FAILED refund lost count or NBT");
                    h.assertTrue(cancel.attempts == 0, "refund attempted fallible world delivery");
                    h.assertTrue(f.retainedCount() == (failed ? 0 : 1), "failed store changed library");
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = "absorption_empty")
    public static void explicitRecipePreservesStackWhenPolicyTightensMidCraft(GameTestHelper h) {
        for (int count : new int[]{1, 8}) {
            try (Fixture f = new Fixture(h)) {
                f.fillInventory();
                AbstractContainerMenu menu = f.crafting(true);
                menu.getSlot(1).set(new ItemStack(ModItems.GUIDE_TOME.get()));
                ItemStack source = paperWithData(count);
                AbsorptionPolicy.markExtracted(source);
                ItemStack expected = source.copy();
                menu.getSlot(2).set(source);
                h.assertTrue(menu.getSlot(0).hasItem(), "explicit recipe preview missing");

                // Tighten global exclusions between preview and take: must consume input tome once
                // and leave the exact book stack intact with zero duplication and zero drops.
                AbsorptionPolicy.rebuild(List.of("minecraft:paper"), List.of());
                CancelDrops cancel = new CancelDrops();
                MinecraftForge.EVENT_BUS.register(cancel);
                try {
                    menu.clicked(0, 0, ClickType.PICKUP, f.player);
                } finally {
                    MinecraftForge.EVENT_BUS.unregister(cancel);
                    AbsorptionPolicy.rebuild(GuideTomeConfig.DEFAULT_ABSORB_EXCLUSION_ITEMS,
                            GuideTomeConfig.DEFAULT_ABSORB_EXCLUSION_MODS);
                }
                h.assertTrue(menu.getCarried().is(ModItems.GUIDE_TOME.get()), "tome result missing");
                h.assertTrue(menu.getSlot(1).getItem().isEmpty(), "input tome duplicated on mid-craft reload");
                h.assertTrue(ItemStack.matches(menu.getSlot(2).getItem(), expected),
                        "mid-craft reload lost or duplicated book count/NBT");
                h.assertTrue(cancel.attempts == 0, "mid-craft reload attempted fallible world delivery");
                h.assertTrue(f.retainedCount() == 0, "mid-craft excluded book mutated library");
            }
        }
        h.succeed();
    }

    @GameTest(template = "absorption_empty")
    public static void explicitPreviewIsPureAndActualTakeStoresOne(GameTestHelper h) {
        try (Fixture f = new Fixture(h)) {
            AbstractContainerMenu menu = f.crafting(false);
            menu.getSlot(1).set(new ItemStack(ModItems.GUIDE_TOME.get()));
            ItemStack source = paperWithData(8);
            AbsorptionPolicy.markExtracted(source);
            menu.getSlot(2).set(source);
            CraftingContainer grid = f.player.inventoryMenu.getCraftSlots();
            TomeAbsorbRecipe recipe = new TomeAbsorbRecipe(new ResourceLocation("guidetome", "tome_absorb"), CraftingBookCategory.MISC);
            for (int i = 0; i < 3; i++) {
                h.assertTrue(recipe.matches(grid, h.getLevel()), "explicit recipe must match");
                recipe.assemble(grid, h.getLevel().registryAccess());
                var unattended = recipe.getRemainingItems(grid);
                h.assertTrue(unattended.get(1).getCount() == 1, "no-player remainder must preserve book");
            }
            h.assertTrue(!f.data.hasBook(KEY) && source.getCount() == 8, "preview wrote to library or grid");
            menu.quickMoveStack(f.player, 0);
            h.assertTrue(f.retainedCount() == 1, "actual take failed to store");
            h.assertTrue(menu.getSlot(2).getItem().getCount() == 7, "actual take consumed more than one");
            h.assertTrue(!AbsorptionPolicy.isExtracted(f.data.getBookStack(KEY)), "retained extraction marker not sanitized");
            h.assertTrue(AbsorptionPolicy.isExtracted(menu.getSlot(2).getItem()), "remainder marker changed");
            h.assertTrue(menu.getSlot(1).getItem().isEmpty(), "input tome was not charged");
            h.assertTrue(f.player.getInventory().countItem(ModItems.GUIDE_TOME.get()) == 1, "tome was lost or duplicated");
        }
        h.succeed();
    }

    @GameTest(template = "absorption_empty")
    public static void unsafeCopyIsRejectedBeforeChargingAndStillExtractable(GameTestHelper h) {
        try (Fixture f = new Fixture(h)) {
            BookKey key = new BookKey(SYSTEM, new ResourceLocation("minecraft", "enchanted_book"));
            ItemStack enchanted = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(Enchantments.SHARPNESS, 5));
            f.data.unlockBook(key, enchanted);
            f.player.getInventory().add(new ItemStack(Items.BOOK, 3));
            h.assertTrue(BookCopy.copy(f.player, key) == BookCopy.Result.NOT_COPYABLE, "unsafe retained book copied");
            h.assertTrue(f.player.getInventory().countItem(Items.BOOK) == 3, "unsafe copy charged cost");
            h.assertTrue(f.player.getInventory().countItem(Items.ENCHANTED_BOOK) == 0, "unsafe physical copy delivered");
            h.assertTrue(f.data.hasBook(key), "copy rejection destroyed recoverable entry");
            h.assertTrue(ItemStack.matches(BookExtraction.materialize(f.data, key), enchanted), "original ceased to be extractable");
        }
        h.succeed();
    }

    private static ItemStack paperWithData(int count) {
        ItemStack stack = new ItemStack(Items.PAPER, count);
        stack.getOrCreateTag().putString("edition", "original");
        return stack;
    }

    public static final class CancelDrops {
        int attempts;
        @SubscribeEvent public void join(EntityJoinLevelEvent event) {
            if (event.getEntity() instanceof ItemEntity) {
                attempts++;
                event.setCanceled(true);
            }
        }
    }

    private static final class Fixture implements AutoCloseable {
        final ServerPlayer player;
        final IGuideTomeData data;
        final boolean oldWhole = GuideTomeConfig.COMMON.absorbWholeStack.get();
        final boolean oldCraft = GuideTomeConfig.COMMON.absorbOnCraft.get();
        final boolean oldPickup = GuideTomeConfig.COMMON.absorbOnPickup.get();
        final int oldInterval = GuideTomeConfig.COMMON.sweepIntervalTicks.get();

        Fixture(GameTestHelper h) {
            GuideTomeConfig.COMMON.absorbOnCraft.set(true);
            GuideTomeConfig.COMMON.absorbOnPickup.set(true);
            GuideTomeConfig.COMMON.sweepIntervalTicks.set(1200);
            AdapterRegistry.get().registerAdapter(PAPER);
            FakePlayer candidate;
            do {
                candidate = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "tome-test"));
            } while (Math.floorMod(candidate.server.getTickCount() - candidate.getId(), 1200) == 0);
            player = candidate;
            // The scheduler iterates the real player list. FakePlayer has a packet sink but no
            // handshake channel; registering it directly avoids pretending a network login occurred.
            serverPlayers(player.server.getPlayerList()).add(player);
            player.setPos(h.absolutePos(new net.minecraft.core.BlockPos(2, 1, 2)).getCenter());
            player.getInventory().clearContent();
            data = GuideTomeCapabilities.get(player).orElseThrow();
            h.assertTrue(data.getBooks().isEmpty(), "fresh test player unexpectedly has library data");
        }

        AbstractContainerMenu crafting(boolean table) {
            player.containerMenu = table
                    ? new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(player.level(), player.blockPosition()))
                    : player.inventoryMenu;
            return player.containerMenu;
        }

        void fillInventory() {
            for (int i = 0; i < player.getInventory().items.size(); i++) {
                player.getInventory().items.set(i, new ItemStack(Items.STONE, 64));
            }
        }

        void endTick() {
            ServerTickHandler.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END, () -> true, player.server));
        }

        int paperCount() { return player.getInventory().countItem(Items.PAPER); }
        int retainedCount() { return data.getBookStack(KEY).getCount(); }

        @Override public void close() {
            player.reviveCaps();
            player.getInventory().clearContent();
            player.containerMenu.setCarried(ItemStack.EMPTY);
            serverPlayers(player.server.getPlayerList()).remove(player);
            MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
            AdapterRegistry.get().unregisterAdapter(SYSTEM);
            GuideTomeConfig.COMMON.absorbWholeStack.set(oldWhole);
            GuideTomeConfig.COMMON.absorbOnCraft.set(oldCraft);
            GuideTomeConfig.COMMON.absorbOnPickup.set(oldPickup);
            GuideTomeConfig.COMMON.sweepIntervalTicks.set(oldInterval);
        }

        @SuppressWarnings("unchecked")
        private static List<ServerPlayer> serverPlayers(PlayerList list) {
            try {
                var field = PlayerList.class.getDeclaredField("players");
                field.setAccessible(true);
                return (List<ServerPlayer>) field.get(list);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Cannot register runtime test player", error);
            }
        }
    }
}
