package com.otectus.guidetome.gametest;

import com.mojang.authlib.GameProfile;
import com.otectus.guidetome.GuideTomeConfig;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.api.GuideTomeAPI;
import com.otectus.guidetome.api.IGuideTomeData;
import com.otectus.guidetome.capability.GuideTomeCapabilities;
import com.otectus.guidetome.capability.GuideTomeData;
import com.otectus.guidetome.capability.ModAttachments;
import com.otectus.guidetome.event.ServerTickHandler;
import com.otectus.guidetome.impl.AbsorptionPolicy;
import com.otectus.guidetome.impl.AdapterRegistry;
import com.otectus.guidetome.impl.BookCopy;
import com.otectus.guidetome.impl.BookExtraction;
import com.otectus.guidetome.impl.FunctionalItemDetector;
import com.otectus.guidetome.integration.ModTags;
import com.otectus.guidetome.integration.curios.CuriosSupport;
import com.otectus.guidetome.integration.guideme.GuideMeAdapter;
import com.otectus.guidetome.integration.modonomicon.ModonomiconGuideAdapter;
import com.otectus.guidetome.item.ModItems;
import com.otectus.guidetome.recipe.TomeAbsorbRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Runs real NeoForge 1.21.1 menus, attachments, data components, events and inventory mutations. */
@GameTestHolder("guidetome")
@PrefixGameTestTemplate(false)
public final class AbsorptionGameTests {

    private static final ResourceLocation SYSTEM = ResourceLocation.fromNamespaceAndPath("guidetome", "runtime_test");
    private static final BookKey KEY = new BookKey(SYSTEM, ResourceLocation.fromNamespaceAndPath("minecraft", "paper"));
    private static final GuideSystemAdapter PAPER = new GuideSystemAdapter() {
        @Override public ResourceLocation systemId() { return SYSTEM; }
        @Override public Optional<BookKey> identify(ItemStack stack) {
            return stack.is(Items.PAPER) ? Optional.of(KEY) : Optional.empty();
        }
        @Override public void open(BookKey key, Player player) {}
    };

    @GameTest(template = "absorption_empty")
    public static void allApotheosisAndApothicEnchantingTomesAreProtectedEvenWithAnAllowTag(GameTestHelper h) {
        try (Fixture f = new Fixture(h)) {
            for (String namespace : List.of("apotheosis", "apothic_enchanting")) {
                for (String path : AbsorptionSafetyFixtures.APOTHEOSIS_TOMES) {
                    ResourceLocation id = ResourceLocation.fromNamespaceAndPath(namespace, path);
                    ItemStack tome = new ItemStack(BuiltInRegistries.ITEM.get(id), 8);
                    h.assertTrue(!tome.isEmpty() && tome.is(ModTags.Items.GUIDE_BOOKS),
                            "missing registered/tagged test tome " + id);
                    h.assertTrue(FunctionalItemDetector.evaluate(tome).reason() == FunctionalItemDetector.Reason.APOTHEOSIS_TOME,
                            "blank functional tome escaped global classification: " + id);
                    h.assertTrue(GuideTomeAPI.identify(tome).isEmpty(),
                            "allow tag bypassed protection: " + id);
                    AbsorptionPolicy.markExtracted(tome);
                    h.assertTrue(AdapterRegistry.get().identifyForExplicitAction(tome).isEmpty(),
                            "explicit action bypassed protection: " + id);
                    f.player.getInventory().items.set(0, tome);
                    ServerTickHandler.sweep(f.player);
                    h.assertTrue(tome.getCount() == 8, "protected tome stack consumed: " + id);
                }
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
            NeoForge.EVENT_BUS.post(new PlayerEvent.ItemCraftedEvent(f.player, detached, new SimpleContainer(4)));
            NeoForge.EVENT_BUS.post(new PlayerEvent.ItemSmeltedEvent(f.player, detached));
            h.assertTrue(ItemStack.matches(before, detached), "notification mutated event-owned output");
            h.assertTrue(!f.data.hasBook(KEY), "notification stored an item before ownership was established");
            f.player.containerMenu.setCarried(paperWithData(8));
            f.endTick();
            h.assertTrue(f.player.containerMenu.getCarried().getCount() == 7, "cursor did not lose exactly one");
            h.assertTrue(f.retainedCount() == 1, "cursor did not retain one");
            h.assertTrue(customTag(f.data.getBookStack(KEY)).getString("edition").equals("original"),
                    "retained custom_data lost");
            h.assertTrue(customTag(f.player.containerMenu.getCarried()).getString("edition").equals("original"),
                    "cursor custom_data lost");
        }
        h.succeed();
    }

    @GameTest(template = "absorption_empty")
    public static void pickupAndOffhandSweepsConsumeOnlyOneNewBook(GameTestHelper h) {
        for (boolean legacyFlag : new boolean[]{true, false}) {
            try (Fixture f = new Fixture(h)) {
                GuideTomeConfig.COMMON.absorbWholeStack.set(legacyFlag);
                ItemEntity item = new ItemEntity(h.getLevel(), f.player.getX(), f.player.getY(), f.player.getZ(), paperWithData(8));
                item.setNoPickUpDelay();
                ItemEntityPickupEvent.Pre pickup = new ItemEntityPickupEvent.Pre(f.player, item);
                NeoForge.EVENT_BUS.post(pickup);
                h.assertTrue(pickup.canPickup() != TriState.FALSE && item.getItem().getCount() == 7,
                        "pickup destroyed extra copies");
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
    public static void pickupRespectsPickupDelayAndTargetOwner(GameTestHelper h) {
        try (Fixture f = new Fixture(h)) {
            // Freshly dropped book with active pickup delay must NOT be absorbed on Pre collision.
            ItemEntity delayed = new ItemEntity(h.getLevel(), f.player.getX(), f.player.getY(), f.player.getZ(), paperWithData(1));
            delayed.setPickUpDelay(20);
            NeoForge.EVENT_BUS.post(new ItemEntityPickupEvent.Pre(f.player, delayed));
            h.assertTrue(!f.data.hasBook(KEY) && delayed.getItem().getCount() == 1,
                    "pickup handler ignored active pickup delay");

            // Item targeted to another player must NOT be absorbed by a bystander.
            ItemEntity targeted = new ItemEntity(h.getLevel(), f.player.getX(), f.player.getY(), f.player.getZ(), paperWithData(1));
            targeted.setNoPickUpDelay();
            targeted.setTarget(UUID.randomUUID());
            NeoForge.EVENT_BUS.post(new ItemEntityPickupEvent.Pre(f.player, targeted));
            h.assertTrue(!f.data.hasBook(KEY) && targeted.getItem().getCount() == 1,
                    "pickup handler absorbed another player's targeted item");
        }
        h.succeed();
    }

    @GameTest(template = "absorption_empty")
    public static void explicitRecipeReturnsDuplicatesAndMidCraftExclusionsWithoutDelivery(GameTestHelper h) {
        for (boolean excludedMidCraft : new boolean[]{false, true}) {
            for (int count : new int[]{1, 8}) {
                try (Fixture f = new Fixture(h)) {
                    if (!excludedMidCraft) f.data.unlockBook(KEY, paperWithData(1));
                    f.fillInventory();
                    AbstractContainerMenu menu = f.crafting(true);
                    menu.getSlot(1).set(new ItemStack(ModItems.GUIDE_TOME.get()));
                    ItemStack source = paperWithData(count);
                    AbsorptionPolicy.markExtracted(source);
                    ItemStack expected = source.copy();
                    menu.getSlot(2).set(source);
                    h.assertTrue(menu.getSlot(0).hasItem(), "explicit recipe missing");
                    if (excludedMidCraft) {
                        // Simulate a reload/policy tightening between preview and take: recipe must fail closed.
                        AbsorptionPolicy.rebuild(List.of("minecraft:paper"), List.of());
                    }
                    CancelDrops cancel = new CancelDrops();
                    NeoForge.EVENT_BUS.register(cancel);
                    try {
                        menu.clicked(0, 0, ClickType.PICKUP, f.player);
                    } finally {
                        NeoForge.EVENT_BUS.unregister(cancel);
                        AbsorptionPolicy.rebuild(GuideTomeConfig.DEFAULT_ABSORB_EXCLUSION_ITEMS,
                                GuideTomeConfig.DEFAULT_ABSORB_EXCLUSION_MODS);
                    }
                    h.assertTrue(menu.getCarried().is(ModItems.GUIDE_TOME.get()), "tome result missing");
                    h.assertTrue(menu.getSlot(1).getItem().isEmpty(), "input tome duplicated");
                    h.assertTrue(ItemStack.matches(menu.getSlot(2).getItem(), expected),
                            "duplicate/fail-closed refund lost count or components");
                    h.assertTrue(cancel.attempts == 0, "refund attempted fallible world delivery");
                    h.assertTrue(f.retainedCount() == (excludedMidCraft ? 0 : 1),
                            "fail-closed craft mutated library");
                }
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
            CraftingInput grid = f.player.inventoryMenu.getCraftSlots().asCraftInput();
            TomeAbsorbRecipe recipe = new TomeAbsorbRecipe(CraftingBookCategory.MISC);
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
            BookKey key = new BookKey(SYSTEM, ResourceLocation.fromNamespaceAndPath("minecraft", "enchanted_book"));
            Holder<Enchantment> sharpness = h.getLevel().registryAccess()
                    .registryOrThrow(Registries.ENCHANTMENT)
                    .getHolderOrThrow(Enchantments.SHARPNESS);
            ItemStack enchanted = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(sharpness, 5));
            f.data.unlockBook(key, enchanted);
            f.player.getInventory().add(new ItemStack(Items.BOOK, 3));
            h.assertTrue(BookCopy.copy(f.player, key) == BookCopy.Result.NOT_COPYABLE, "unsafe retained book copied");
            h.assertTrue(f.player.getInventory().countItem(Items.BOOK) == 3, "unsafe copy charged cost");
            h.assertTrue(f.player.getInventory().countItem(Items.ENCHANTED_BOOK) == 0, "unsafe physical copy delivered");
            h.assertTrue(f.data.hasBook(key), "copy rejection destroyed recoverable entry");
            h.assertTrue(ItemStack.matches(BookExtraction.materialize(f.data, key), enchanted),
                    "original ceased to be extractable");
        }
        h.succeed();
    }

    @GameTest(template = "absorption_empty")
    public static void soulboundTomeAndLibrarySurviveDeathAndRespawn(GameTestHelper h) {
        try (Fixture f = new Fixture(h)) {
            f.data.unlockBook(KEY, paperWithData(1));
            f.data.toggleFavorite(KEY);
            f.data.setAbsorptionPaused(true);

            // Simulate death drops containing one Guide Tome plus an ordinary stone stack.
            ItemEntity tomeDrop = new ItemEntity(h.getLevel(), f.player.getX(), f.player.getY(), f.player.getZ(),
                    new ItemStack(ModItems.GUIDE_TOME.get()));
            ItemEntity stoneDrop = new ItemEntity(h.getLevel(), f.player.getX(), f.player.getY(), f.player.getZ(),
                    new ItemStack(Items.STONE, 4));
            Collection<ItemEntity> drops = new ArrayList<>(List.of(tomeDrop, stoneDrop));
            NeoForge.EVENT_BUS.post(new LivingDropsEvent(f.player, h.getLevel().damageSources().generic(), drops, false));

            h.assertTrue(drops.size() == 1 && drops.iterator().next() == stoneDrop,
                    "SoulboundHandler must remove Guide Tome from death drops without touching other items");
            h.assertTrue(f.data.getStashedTomes() == 1, "death must stash exactly one tome");

            // Simulate NeoForge PlayerEvent.Clone (death -> respawned player): AttachmentInternals
            // copies PLAYER_DATA (copyOnDeath), and CapabilityEvents.onPlayerClone (LOW) drains
            // stashedTomes back into the respawned player's inventory.
            FakePlayer respawned = new FakePlayer(h.getLevel(), f.player.getGameProfile());
            respawned.setPos(f.player.position());
            NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(respawned, f.player, true));
            IGuideTomeData afterClone = GuideTomeCapabilities.get(respawned).orElseThrow();

            h.assertTrue(afterClone.hasBook(KEY), "library entry lost across death clone");
            h.assertTrue(afterClone.isFavorite(KEY), "favorite lost across death clone");
            h.assertTrue(afterClone.isAbsorptionPaused(), "pause flag lost across death clone");
            h.assertTrue(customTag(afterClone.getBookStack(KEY)).getString("edition").equals("original"),
                    "retained components lost across death clone");
            int invTomes = respawned.getInventory().countItem(ModItems.GUIDE_TOME.get());
            int curioTomes = CuriosSupport.isTomeEquipped(respawned) ? 1 : 0;
            h.assertTrue(invTomes + curioTomes == 1,
                    "death clone failed to restore soulbound tome (inv=" + invTomes + ", curio=" + curioTomes + ")");
            if (CuriosSupport.isAvailable()) {
                h.assertTrue(curioTomes == 1,
                        "with Curios loaded, restored tome should prefer the empty guide_tome curio slot");
            }
            h.assertTrue(afterClone.getStashedTomes() == 0, "stashedTomes not drained on clone");

            // Firing PlayerRespawnEvent afterwards must not duplicate the already-restored tome.
            NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(respawned, false));
            int invAfter = respawned.getInventory().countItem(ModItems.GUIDE_TOME.get());
            int curioAfter = CuriosSupport.isTomeEquipped(respawned) ? 1 : 0;
            h.assertTrue(invAfter + curioAfter == 1,
                    "respawn duplicated soulbound tome (inv=" + invAfter + ", curio=" + curioAfter + ")");
        }
        h.succeed();
    }

    @GameTest(template = "absorption_empty")
    public static void sneakUseOffhandReabsorbsExtractedBookPreservingComponents(GameTestHelper h) {
        try (Fixture f = new Fixture(h)) {
            ItemStack extracted = paperWithData(3);
            AbsorptionPolicy.markExtracted(extracted);
            f.player.getInventory().items.set(0, new ItemStack(ModItems.GUIDE_TOME.get()));
            f.player.getInventory().selected = 0;
            f.player.getInventory().offhand.set(0, extracted);
            f.player.setShiftKeyDown(true);

            ModItems.GUIDE_TOME.get().use(h.getLevel(), f.player, InteractionHand.MAIN_HAND);

            h.assertTrue(f.data.hasBook(KEY), "sneak-use offhand reabsorption did not store book");
            h.assertTrue(f.player.getOffhandItem().getCount() == 2,
                    "sneak-use must consume exactly one copy from offhand stack");
            h.assertTrue(!AbsorptionPolicy.isExtracted(f.data.getBookStack(KEY)),
                    "retained stack must have extraction marker stripped");
            h.assertTrue(customTag(f.data.getBookStack(KEY)).getString("edition").equals("original"),
                    "retained custom_data lost during offhand reabsorption");

            // Sneak-using again with duplicate in offhand must leave remaining 2 untouched.
            ModItems.GUIDE_TOME.get().use(h.getLevel(), f.player, InteractionHand.MAIN_HAND);
            h.assertTrue(f.player.getOffhandItem().getCount() == 2,
                    "duplicate offhand reabsorption must not consume extra copies");
        }
        h.succeed();
    }

    @GameTest(template = "absorption_empty")
    public static void guideMeAndModonomiconComponentBooksStayDistinctAndLossless(GameTestHelper h) {
        GuideMeAdapter guideMe = new GuideMeAdapter();
        ModonomiconGuideAdapter modonomicon = new ModonomiconGuideAdapter();

        ResourceLocation ae2Id = ResourceLocation.fromNamespaceAndPath("ae2", "guide");
        ResourceLocation extAeId = ResourceLocation.fromNamespaceAndPath("extendedae", "guide");
        ItemStack ae2 = GuideMeAdapter.synthesizeStack(ae2Id);
        ItemStack extAe = GuideMeAdapter.synthesizeStack(extAeId);
        BookKey ae2Key = guideMe.identify(ae2).orElseThrow();
        BookKey extAeKey = guideMe.identify(extAe).orElseThrow();
        h.assertTrue(!ae2Key.equals(extAeKey), "distinct GuideME guide_id components must produce distinct BookKeys");

        ResourceLocation occId = ResourceLocation.fromNamespaceAndPath("occultism", "dictionary_of_spirits");
        ResourceLocation demoId = ResourceLocation.fromNamespaceAndPath("modonomicon", "demo");
        ItemStack occ = ModonomiconGuideAdapter.synthesizeStack(occId);
        ItemStack demo = ModonomiconGuideAdapter.synthesizeStack(demoId);
        BookKey occKey = modonomicon.identify(occ).orElseThrow();
        BookKey demoKey = modonomicon.identify(demo).orElseThrow();
        h.assertTrue(!occKey.equals(demoKey), "distinct Modonomicon book_id components must produce distinct BookKeys");

        GuideTomeData data = new GuideTomeData();
        data.unlockBook(ae2Key, ae2);
        data.unlockBook(extAeKey, extAe);
        data.unlockBook(occKey, occ);
        data.unlockBook(demoKey, demo);

        // Save and reload via real server registry access to verify component serialization fidelity.
        var provider = h.getLevel().registryAccess();
        CompoundTag saved = data.serializeNBT(provider);
        GuideTomeData reloaded = new GuideTomeData();
        reloaded.deserializeNBT(provider, saved);

        h.assertTrue(ae2Id.equals(GuideMeAdapter.readGuideId(BookExtraction.materialize(reloaded, ae2Key))),
                "AE2 GuideME component lost across save/reload/extract");
        h.assertTrue(extAeId.equals(GuideMeAdapter.readGuideId(BookExtraction.materialize(reloaded, extAeKey))),
                "ExtendedAE GuideME component lost across save/reload/extract");
        h.assertTrue(occId.equals(ModonomiconGuideAdapter.readBookId(BookExtraction.materialize(reloaded, occKey))),
                "Occultism Modonomicon component lost across save/reload/extract");
        h.assertTrue(demoId.equals(ModonomiconGuideAdapter.readBookId(BookExtraction.materialize(reloaded, demoKey))),
                "Demo Modonomicon component lost across save/reload/extract");
        h.succeed();
    }

    private static ItemStack paperWithData(int count) {
        ItemStack stack = new ItemStack(Items.PAPER, count);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString("edition", "original"));
        return stack;
    }

    private static CompoundTag customTag(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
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
            serverPlayers(player.server.getPlayerList()).add(player);
            player.setPos(h.absolutePos(new BlockPos(2, 1, 2)).getCenter());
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
            ServerTickHandler.onServerTick(new ServerTickEvent.Post(() -> true, player.server));
        }

        int paperCount() { return player.getInventory().countItem(Items.PAPER); }
        int retainedCount() { return data.getBookStack(KEY).getCount(); }

        @Override public void close() {
            player.setShiftKeyDown(false);
            player.getInventory().clearContent();
            player.containerMenu.setCarried(ItemStack.EMPTY);
            serverPlayers(player.server.getPlayerList()).remove(player);
            NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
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
