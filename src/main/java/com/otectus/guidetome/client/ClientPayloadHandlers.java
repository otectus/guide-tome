package com.otectus.guidetome.client;

import com.otectus.guidetome.network.SyncAbsorptionPausedPacket;
import com.otectus.guidetome.network.SyncDataPacket;
import com.otectus.guidetome.network.SyncFavoritePacket;
import com.otectus.guidetome.network.UnlockBookPacket;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client-side payload handlers, isolated under {@code client/} so dedicated servers never load
 * client UI or toast classes when registering payloads.
 */
public final class ClientPayloadHandlers {

    private ClientPayloadHandlers() {}

    public static void handleSyncData(SyncDataPacket msg, IPayloadContext context) {
        ClientDataCache.acceptSync(msg);
    }

    public static void handleUnlockBook(UnlockBookPacket msg, IPayloadContext context) {
        ClientDataCache.acceptUnlock(msg.key(), msg.stack());
    }

    public static void handleSyncFavorite(SyncFavoritePacket msg, IPayloadContext context) {
        ClientDataCache.acceptFavorite(msg.key(), msg.favorite());
    }

    public static void handleSyncAbsorptionPaused(SyncAbsorptionPausedPacket msg, IPayloadContext context) {
        ClientDataCache.acceptAbsorptionPaused(msg.paused());
    }
}
