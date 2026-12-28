package com.otectus.guidetome.integration.curios;

import com.otectus.guidetome.GuideTome;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/**
 * The class-load boundary in front of every Curios-typed class in this mod.
 *
 * <p><b>This file must never import anything from {@code top.theillusivec4.curios}.</b>
 */
public final class CuriosSupport {

    /** Slot identifier. Curios slot ids are global and merge across mods, so this stays specific. */
    public static final String SLOT = "guide_tome";

    private static final boolean AVAILABLE = detect();

    private CuriosSupport() {}

    private static boolean detect() {
        try {
            ModList list = ModList.get();
            return list != null && list.isLoaded("curios");
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isAvailable() {
        return AVAILABLE;
    }

    /** Registers the tome's curio behaviour. Called from {@code ModIntegrations.setupAll()}. */
    public static void setup() {
        if (!AVAILABLE) {
            GuideTome.LOGGER.debug("Curios not loaded — skipping Guide Tome curio slot registration");
            return;
        }
        try {
            CuriosIntegration.register();
            GuideTome.LOGGER.info("Guide Tome: Curios detected, '{}' slot behaviour registered", SLOT);
        } catch (Throwable t) {
            GuideTome.LOGGER.error("Guide Tome: failed to register Curios integration", t);
        }
    }

    /** Whether the player is wearing the tome in its curio slot. */
    public static boolean isTomeEquipped(Player player) {
        if (!AVAILABLE || player == null) return false;
        try {
            return CuriosIntegration.isTomeEquipped(player);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Tries to place {@code tome} in the player's empty curio slot.
     *
     * @return true if it was equipped; false means the caller should fall back to the inventory.
     */
    public static boolean tryEquip(ServerPlayer player, ItemStack tome) {
        if (!AVAILABLE || player == null || tome == null || tome.isEmpty()) return false;
        try {
            return CuriosIntegration.tryEquip(player, tome);
        } catch (Throwable t) {
            GuideTome.LOGGER.warn("Guide Tome: could not equip tome into the curio slot", t);
            return false;
        }
    }
}
