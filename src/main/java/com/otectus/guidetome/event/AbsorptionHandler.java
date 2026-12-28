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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@EventBusSubscriber(modid = GuideTome.MOD_ID)
public final class AbsorptionHandler {

    private static final int MAX_UNRECOGNIZED_LOGGED = 512;
    private static final Set<ResourceLocation> UNRECOGNIZED_LOGGED = ConcurrentHashMap.newKeySet();
    private static final AtomicInteger UNRECOGNIZED_SLOTS = new AtomicInteger();

    private AbsorptionHandler() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onItemPickup(ItemEntityPickupEvent.Pre event) {
        if (event.canPickup().isFalse()) return;
        if (!GuideTomeConfig.COMMON.absorbOnPickup.get()) return;
        if (!(event.getPlayer() instanceof ServerPlayer sp)) return;
        if (GuideTomeAPI.isAbsorptionPaused(sp)) return;

        ItemEntity itemEntity = event.getItemEntity();
        // NeoForge fires ItemEntityPickupEvent.Pre before vanilla's pickupDelay and target checks.
        // Honor those rules unless an earlier listener explicitly forced pickup with TriState.TRUE,
        // so tossing a book or touching another player's targeted item never absorbs it prematurely.
        if (!event.canPickup().isTrue()) {
            if (itemEntity.hasPickUpDelay()) return;
            UUID target = itemEntity.getTarget();
            if (target != null && !target.equals(sp.getUUID())) return;
        }

        ItemStack stack = itemEntity.getItem();
        Optional<BookKey> maybe = GuideTomeAPI.identify(stack);
        if (maybe.isEmpty()) {
            logUnrecognizedBookLike(stack);
            return;
        }
        BookKey key = maybe.get();
        UnlockResult result = GuideTomeAPI.unlockBook(sp, key, stack);
        AbsorptionLog.decision("pickup", stack, maybe, result);
        int consumed = AbsorptionPolicy.consumptionFor(result, stack.getCount());
        if (consumed <= 0) return;
        if (consumed >= stack.getCount()) {
            itemEntity.discard();
            event.setCanPickup(TriState.FALSE);
            return;
        }
        // Partial absorption: shrink the live stack in place so vanilla picks up the remainder.
        // Never call itemEntity.setItem(...) here (explicitly forbidden by ItemEntityPickupEvent).
        stack.shrink(consumed);
    }

    @SubscribeEvent
    public static void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp
                && ModItems.GUIDE_TOME.isBound()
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

    private static void requestCreationSweep(Player player) {
        if (!(player instanceof ServerPlayer sp)) return;
        if (GuideTomeAPI.isAbsorptionPaused(sp)) return;
        ServerTickHandler.requestSweep(sp);
    }

    private static void logUnrecognizedBookLike(ItemStack stack) {
        if (GuideTomeConfig.COMMON.absorbUnknownBooks.get()) return;
        if (stack.isEmpty()) return;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) return;
        if (UNRECOGNIZED_LOGGED.contains(id)) return;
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
