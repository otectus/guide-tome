package com.otectus.guidetome.event;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.GuideTomeConfig;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideTomeAPI;
import com.otectus.guidetome.api.UnlockResult;
import com.otectus.guidetome.impl.AbsorptionLog;
import com.otectus.guidetome.impl.AbsorptionPolicy;
import com.otectus.guidetome.item.ModItems;
import com.otectus.guidetome.recipe.TomeAbsorbRecipe;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = GuideTome.MOD_ID)
public final class AbsorptionHandler {

    /** Cap so the once-per-item de-dup set can't grow without bound on a long-running server. */
    private static final int MAX_UNRECOGNIZED_LOGGED = 512;
    private static final Set<ResourceLocation> UNRECOGNIZED_LOGGED = ConcurrentHashMap.newKeySet();
    private static final java.util.concurrent.atomic.AtomicInteger UNRECOGNIZED_SLOTS =
            new java.util.concurrent.atomic.AtomicInteger();

    private AbsorptionHandler() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onItemPickup(EntityItemPickupEvent event) {
        if (event.isCanceled()) return;
        if (!GuideTomeConfig.COMMON.absorbOnPickup.get()) return;
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        if (GuideTomeAPI.isAbsorptionPaused(sp)) return;
        ItemStack stack = event.getItem().getItem();
        Optional<BookKey> maybe = GuideTomeAPI.identify(stack);
        if (maybe.isEmpty()) {
            logUnrecognizedBookLike(stack);
            return;
        }
        BookKey key = maybe.get();
        UnlockResult result = GuideTomeAPI.unlockBook(sp, key, stack);
        AbsorptionLog.decision("pickup", stack, maybe, result);
        // Only consume once the book is reliably stored; on FAILED (e.g. capability not yet
        // attached) leave the item on the ground so it is never silently destroyed.
        int consumed = AbsorptionPolicy.consumptionFor(result, stack.getCount());
        if (consumed <= 0) return;
        if (consumed >= stack.getCount()) {
            event.getItem().discard();
            event.setCanceled(true);
            return;
        }
        // Partial absorption: take our copy and let vanilla hand the remainder to the player. The
        // event is deliberately left uncanceled so the shrunken stack is still picked up.
        //
        // Mutating in place is what makes this work: ItemEntity.playerTouch captures its stack
        // reference before firing this event and then adds that same object to the inventory, so the
        // shrink is already visible to the rest of the pickup. Do NOT hand the entity a copy via
        // setItem() to force a client sync — vanilla would keep adding the original while the entity
        // held the copy, corrupting the pickup statistics. (setItem with this same reference is a
        // no-op anyway: the data watcher compares by identity and never marks itself dirty.)
        stack.shrink(consumed);
    }

    @SubscribeEvent
    public static void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp
                && ModItems.GUIDE_TOME.isPresent()
                && event.getCrafting().is(ModItems.GUIDE_TOME.get())) {
            TomeAbsorbRecipe.noteTomeCraftTake(sp);
        }
        if (!GuideTomeConfig.COMMON.absorbOnCraft.get()) return;
        requestCreationSweep(event.getEntity());
    }

    @SubscribeEvent
    public static void onItemSmelted(PlayerEvent.ItemSmeltedEvent event) {
        if (!GuideTomeConfig.COMMON.absorbOnCraft.get()) return;
        requestCreationSweep(event.getEntity());
    }

    private static void requestCreationSweep(net.minecraft.world.entity.player.Player player) {
        if (!(player instanceof ServerPlayer sp)) return;
        if (GuideTomeAPI.isAbsorptionPaused(sp)) return;
        // The event stack is not guaranteed to be the live stack that vanilla ultimately places in
        // an inventory or on the carried cursor. Defer until the end of the server tick and inspect
        // those authoritative locations instead of unlocking from or shrinking this event snapshot.
        ServerTickHandler.requestSweep(sp);
    }

    private static void logUnrecognizedBookLike(ItemStack stack) {
        // When the keyword catch-all is on it already absorbs book-like items, so anything
        // reaching here is intentionally excluded (blocklisted, a block item, etc.) — don't
        // suggest adding it to config.
        if (GuideTomeConfig.COMMON.absorbUnknownBooks.get()) return;
        if (stack.isEmpty()) return;
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null) return;
        if (UNRECOGNIZED_LOGGED.contains(id)) return;
        // Reserve a slot before inserting, so concurrent pickups cannot push the set past the cap.
        if (UNRECOGNIZED_SLOTS.getAndIncrement() >= MAX_UNRECOGNIZED_LOGGED) {
            UNRECOGNIZED_SLOTS.decrementAndGet();
            return;
        }
        if (!UNRECOGNIZED_LOGGED.add(id)) {
            UNRECOGNIZED_SLOTS.decrementAndGet();
            return;
        }
        String path = id.getPath();
        if (path.contains("book") || path.contains("manual") || path.contains("guide")
                || path.contains("lexicon") || path.contains("tome")) {
            GuideTome.LOGGER.info(
                    "Guide Tome: unrecognized book-like item '{}' — add to config.extraBookItemIds to absorb it",
                    id);
        }
    }
}
