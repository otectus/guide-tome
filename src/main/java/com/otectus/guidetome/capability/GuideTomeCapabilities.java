package com.otectus.guidetome.capability;

import com.otectus.guidetome.api.IGuideTomeData;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;

/**
 * Access facade for a player's Guide Tome library attachment ({@link ModAttachments#PLAYER_DATA}).
 *
 * <p>Preserves the Forge-era helper signature so callers and tests work uniformly. Fails closed to
 * {@link Optional#empty()} if the player is null or the attachment registry is not yet bound (such
 * as inside a headless unit test without NeoForge bootstrapping).
 */
public final class GuideTomeCapabilities {

    private GuideTomeCapabilities() {}

    public static Optional<IGuideTomeData> get(Player player) {
        if (player == null || !ModAttachments.PLAYER_DATA.isBound()) {
            return Optional.empty();
        }
        try {
            return Optional.of(player.getData(ModAttachments.PLAYER_DATA));
        } catch (Throwable t) {
            return Optional.empty();
        }
    }
}
