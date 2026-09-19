package com.otectus.guidetome.event;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.GuideTomeConfig;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideTomeAPI;
import com.otectus.guidetome.api.UnlockResult;
import com.otectus.guidetome.impl.AbsorptionLog;
import com.otectus.guidetome.impl.AbsorptionPolicy;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = GuideTome.MOD_ID)
public final class ServerTickHandler {

    /** UUIDs avoid retaining player/world objects when a logout races a deferred creation sweep. */
    private static final Set<UUID> REQUESTED_SWEEPS = ConcurrentHashMap.newKeySet();

    private ServerTickHandler() {}

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (event.getServer() == null) return;
        int interval = GuideTomeConfig.COMMON.sweepIntervalTicks.get();
        if (interval <= 0) interval = 20;
        int tick = event.getServer().getTickCount();
        for (ServerPlayer sp : event.getServer().getPlayerList().getPlayers()) {
            boolean requested = REQUESTED_SWEEPS.remove(sp.getUUID());
            if (requested || isDueThisTick(tick, sp.getId(), interval)) {
                sweep(sp);
            }
        }
    }

    /** Queue an end-of-server-tick scan after vanilla finishes placing a crafted/smelted output. */
    public static void requestSweep(ServerPlayer player) {
        if (player != null) REQUESTED_SWEEPS.add(player.getUUID());
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        REQUESTED_SWEEPS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        REQUESTED_SWEEPS.clear();
    }

    /**
     * Spreads the sweep across the interval instead of running every online player on the same tick.
     * Each player is still swept exactly once per interval; only the tick it lands on differs, so a
     * 200-player server does 200/interval sweeps per tick rather than 200 on one tick and none on
     * the rest. At {@code interval == 1} every player is due every tick, as before.
     *
     * <p>Package-private and pure so the distribution can be unit-tested without a server.
     */
    static boolean isDueThisTick(int tick, int entityId, int interval) {
        if (interval <= 1) return true;
        // Math.floorMod: entity ids are non-negative in practice, but '%' on a negative id would
        // yield a negative offset and skew the distribution.
        return Math.floorMod(tick - entityId, interval) == 0;
    }

    @SubscribeEvent
    public static void onContainerClose(PlayerContainerEvent.Close event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            sweep(sp);
        }
    }

    public static void sweep(ServerPlayer sp) {
        // Gated here rather than per-slot so the pause also covers the container-close sweep above,
        // and so a paused player costs nothing to skip.
        if (GuideTomeAPI.isAbsorptionPaused(sp)) return;
        Inventory inv = sp.getInventory();
        boolean changed = false;
        changed |= scanContainer(sp, inv.items);
        changed |= scanContainer(sp, inv.offhand);
        changed |= scanCarried(sp);
        if (changed) {
            inv.setChanged();
            sp.inventoryMenu.broadcastChanges();
            if (sp.containerMenu != null && sp.containerMenu != sp.inventoryMenu) {
                sp.containerMenu.broadcastChanges();
            }
        }
    }

    private static boolean scanContainer(ServerPlayer sp, java.util.List<ItemStack> slots) {
        boolean changed = false;
        for (int i = 0; i < slots.size(); i++) {
            ItemStack stack = slots.get(i);
            if (stack.isEmpty()) continue;
            int consumed = consumeCount(sp, stack);
            if (consumed <= 0) continue;
            if (consumed >= stack.getCount()) {
                slots.set(i, ItemStack.EMPTY);
            } else {
                stack.shrink(consumed);
            }
            changed = true;
        }
        return changed;
    }

    private static boolean scanCarried(ServerPlayer sp) {
        if (sp.containerMenu == null) return false;
        ItemStack stack = sp.containerMenu.getCarried();
        if (stack.isEmpty()) return false;
        int consumed = consumeCount(sp, stack);
        if (consumed <= 0) return false;
        if (consumed >= stack.getCount()) {
            sp.containerMenu.setCarried(ItemStack.EMPTY);
        } else {
            stack.shrink(consumed);
        }
        return true;
    }

    /** Attempts one store without mutating the source and answers how much the caller may remove. */
    private static int consumeCount(ServerPlayer sp, ItemStack stack) {
        Optional<BookKey> maybe = GuideTomeAPI.identify(stack);
        if (maybe.isEmpty()) return 0;
        UnlockResult result = GuideTomeAPI.unlockBook(sp, maybe.get(), stack);
        AbsorptionLog.decision("sweep", stack, maybe, result);
        // FAILED and ALREADY_HAD stay physical; a later scan may retry only a failed store.
        return AbsorptionPolicy.consumptionFor(result, stack.getCount());
    }
}
