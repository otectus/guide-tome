package com.otectus.guidetome.impl;

import com.otectus.guidetome.GuideTome;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-player rate limiting for client-to-server requests.
 */
@EventBusSubscriber(modid = GuideTome.MOD_ID)
public final class RequestLimits {

    static final int TICKS_PER_SECOND = 20;

    public enum Kind {
        FAVORITE(-1),
        PAUSE(10),
        COPY(10);

        private final int defaultPerSecond;

        Kind(int defaultPerSecond) {
            this.defaultPerSecond = defaultPerSecond;
        }
    }

    private static final Map<Kind, Map<UUID, Bucket>> BUCKETS = new ConcurrentHashMap<>();

    private RequestLimits() {}

    public static boolean allow(Kind kind, ServerPlayer player, long nowTicks) {
        return allow(kind, player.getUUID(), nowTicks, kind.defaultPerSecond);
    }

    public static boolean allow(Kind kind, UUID playerId, long nowTicks, int perSecond) {
        if (perSecond <= 0) return true;
        return BUCKETS
                .computeIfAbsent(kind, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(playerId, id -> new Bucket())
                .tryAcquire(nowTicks, perSecond);
    }

    public static boolean allowFavoriteToggle(ServerPlayer player, long nowTicks, int perSecond) {
        return allowFavoriteToggle(player.getUUID(), nowTicks, perSecond);
    }

    public static boolean allowFavoriteToggle(UUID playerId, long nowTicks, int perSecond) {
        return allow(Kind.FAVORITE, playerId, nowTicks, perSecond);
    }

    private static long capacity(int perSecond) {
        return (long) perSecond * TICKS_PER_SECOND;
    }

    public static void forget(UUID playerId) {
        for (Map<UUID, Bucket> byPlayer : BUCKETS.values()) {
            byPlayer.remove(playerId);
        }
    }

    public static void reset() {
        BUCKETS.clear();
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        forget(event.getEntity().getUUID());
    }

    private static final class Bucket {
        private long tokens;
        private long lastTick;
        private boolean started;

        synchronized boolean tryAcquire(long nowTicks, int perSecond) {
            long capacity = capacity(perSecond);
            if (!started) {
                tokens = capacity;
                started = true;
            } else {
                long elapsed = Math.max(0L, nowTicks - lastTick);
                tokens = Math.min(capacity, tokens + elapsed * perSecond);
            }
            lastTick = nowTicks;
            if (tokens < TICKS_PER_SECOND) return false;
            tokens -= TICKS_PER_SECOND;
            return true;
        }
    }
}
