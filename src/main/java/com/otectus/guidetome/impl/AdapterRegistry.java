package com.otectus.guidetome.impl;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.api.GuideTomeAPI;
import com.otectus.guidetome.api.IGuideTomeData;
import com.otectus.guidetome.api.UnlockResult;
import com.otectus.guidetome.capability.GuideTomeCapabilities;
import com.otectus.guidetome.event.CapabilityEvents;
import com.otectus.guidetome.network.GuideTomeNetwork;
import com.otectus.guidetome.network.UnlockBookPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

public final class AdapterRegistry implements GuideTomeAPI.Delegate {

    private static final AdapterRegistry INSTANCE = new AdapterRegistry();

    private final LinkedHashMap<ResourceLocation, GuideSystemAdapter> adapters = new LinkedHashMap<>();

    private volatile List<GuideSystemAdapter> snapshot = List.of();

    private AdapterRegistry() {}

    public static AdapterRegistry get() {
        return INSTANCE;
    }

    /** systemId path prefix marking adapters owned by the datapack loader (reload-replaceable). */
    public static final String DATAPACK_PREFIX = "datapack/";

    /** systemId path prefix marking adapters built from the common config (reload-replaceable). */
    public static final String CONFIG_PREFIX = "config/";

    /** systemId of the keyword catch-all, rebuilt alongside the config-derived adapters. */
    public static final String HEURISTIC_PATH = "heuristic";

    /** Adapters whose {@code identify} threw, so the failure is logged once rather than per stack. */
    private final Set<ResourceLocation> failedIdentify = ConcurrentHashMap.newKeySet();

    private final Map<ResourceLocation, Integer> firstSeen = new HashMap<>();
    private int registrationCounter = 0;

    @Override
    public synchronized void registerAdapter(GuideSystemAdapter adapter) {
        put(adapter);
        rebuildSnapshot();
    }

    public synchronized boolean unregisterAdapter(ResourceLocation systemId) {
        boolean removed = adapters.remove(systemId) != null;
        if (removed) {
            failedIdentify.remove(systemId);
            rebuildSnapshot();
        }
        return removed;
    }

    public synchronized void setDatapackAdapters(Collection<GuideSystemAdapter> datapackAdapters) {
        replaceOwned(id -> id.getPath().startsWith(DATAPACK_PREFIX), datapackAdapters);
    }

    public synchronized void setConfigAdapters(Collection<GuideSystemAdapter> configAdapters) {
        replaceOwned(
                id -> id.getPath().startsWith(CONFIG_PREFIX) || HEURISTIC_PATH.equals(id.getPath()),
                configAdapters);
    }

    private void replaceOwned(Predicate<ResourceLocation> ownedPath,
                              Collection<GuideSystemAdapter> replacements) {
        LinkedHashMap<ResourceLocation, GuideSystemAdapter> rebuilt = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, GuideSystemAdapter> e : adapters.entrySet()) {
            ResourceLocation id = e.getKey();
            boolean owned = GuideTome.MOD_ID.equals(id.getNamespace()) && ownedPath.test(id);
            if (!owned) rebuilt.put(id, e.getValue());
        }
        for (GuideSystemAdapter a : replacements) {
            rebuilt.put(a.systemId(), a);
        }
        adapters.clear();
        adapters.putAll(rebuilt);
        for (GuideSystemAdapter a : replacements) {
            failedIdentify.remove(a.systemId());
        }
        rebuildSnapshot();
    }

    private void put(GuideSystemAdapter adapter) {
        ResourceLocation id = adapter.systemId();
        adapters.put(id, adapter);
        firstSeen.putIfAbsent(id, registrationCounter++);
        failedIdentify.remove(id);
    }

    private void rebuildSnapshot() {
        for (ResourceLocation id : adapters.keySet()) {
            firstSeen.putIfAbsent(id, registrationCounter++);
        }
        List<GuideSystemAdapter> rebuilt = new ArrayList<>(adapters.values());
        rebuilt.sort(Comparator.comparingInt(GuideSystemAdapter::priority).reversed()
                .thenComparingInt(a -> firstSeen.getOrDefault(a.systemId(), Integer.MAX_VALUE)));
        snapshot = List.copyOf(rebuilt);
    }

    @Override
    public Optional<GuideSystemAdapter> adapterFor(ResourceLocation systemId) {
        synchronized (this) {
            return Optional.ofNullable(adapters.get(systemId));
        }
    }

    @Override
    public Optional<BookKey> identify(ItemStack stack) {
        return identify(stack, false);
    }

    public Optional<BookKey> identifyForExplicitAction(ItemStack stack) {
        return identify(stack, true);
    }

    private Optional<BookKey> identify(ItemStack stack, boolean allowExtracted) {
        if (stack == null || stack.isEmpty()) return Optional.empty();
        try {
            boolean excluded = allowExtracted
                    ? AbsorptionPolicy.isExcludedForExplicitAction(stack)
                    : AbsorptionPolicy.isExcluded(stack);
            if (excluded) return Optional.empty();
        } catch (Throwable t) {
            GuideTome.LOGGER.error("Guide Tome: absorption policy threw; refusing to absorb", t);
            return Optional.empty();
        }
        for (GuideSystemAdapter a : snapshot) {
            Optional<BookKey> result;
            try {
                result = a.identify(stack);
            } catch (Throwable t) {
                if (failedIdentify.add(a.systemId())) {
                    GuideTome.LOGGER.error(
                            "Guide Tome: adapter {} threw from identify() and will be skipped for this stack "
                                    + "(further failures from this adapter are not logged)",
                            a.systemId(), t);
                }
                continue;
            }
            if (result != null && result.isPresent()) return result;
        }
        return Optional.empty();
    }

    @Override
    public Collection<GuideSystemAdapter> allAdapters() {
        return snapshot;
    }

    @Override
    public boolean isBookUnlocked(Player player, BookKey key) {
        return GuideTomeCapabilities.get(player)
                .map(data -> data.hasBook(key))
                .orElse(false);
    }

    @Override
    public UnlockResult unlockBook(ServerPlayer player, BookKey key) {
        return unlockBook(player, key, ItemStack.EMPTY);
    }

    @Override
    public UnlockResult unlockBook(ServerPlayer player, BookKey key, ItemStack sourceStack) {
        IGuideTomeData data = GuideTomeCapabilities.get(player).orElse(null);
        if (data == null) {
            return UnlockResult.FAILED;
        }
        boolean lackedStoredStack = data.getBookStack(key).isEmpty();
        if (!data.unlockBook(key, sourceStack)) {
            if (lackedStoredStack && !data.getBookStack(key).isEmpty()) {
                GuideTomeNetwork.sendTo(player, new UnlockBookPacket(key, data.getBookStack(key)));
            }
            return UnlockResult.ALREADY_HAD;
        }
        GuideTomeNetwork.sendTo(player, new UnlockBookPacket(key, data.getBookStack(key)));
        return UnlockResult.ADDED;
    }

    @Override
    public boolean lockBook(ServerPlayer player, BookKey key) {
        boolean removed = GuideTomeCapabilities.get(player)
                .map(data -> data.lockBook(key))
                .orElse(false);
        if (removed) {
            CapabilityEvents.syncTo(player);
        }
        return removed;
    }

    @Override
    public Collection<BookKey> getUnlockedBooks(Player player) {
        return GuideTomeCapabilities.get(player)
                .map(IGuideTomeData::getBooks)
                .orElse(List.of());
    }
}
