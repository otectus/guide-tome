package com.otectus.guidetome.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.integration.curios.CuriosSupport;
import com.otectus.guidetome.item.ModItems;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;

@EventBusSubscriber(modid = GuideTome.MOD_ID, value = Dist.CLIENT)
public final class KeyBindings {

    public static final String CATEGORY = "key.categories." + GuideTome.MOD_ID;

    public static final KeyMapping OPEN_TOME = new KeyMapping(
            "key." + GuideTome.MOD_ID + ".open_tome",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            InputConstants.KEY_R,
            CATEGORY);

    private KeyBindings() {}

    /** Wired to the mod event bus from {@link ClientModSetup}. */
    static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(OPEN_TOME);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.screen != null) return;
        while (OPEN_TOME.consumeClick()) {
            if (playerHoldsTome(player)) {
                ClientHooks.openGuideTomeScreen();
            }
        }
    }

    private static boolean playerHoldsTome(LocalPlayer player) {
        Inventory inv = player.getInventory();
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        if (main.is(ModItems.GUIDE_TOME.get()) || off.is(ModItems.GUIDE_TOME.get())) return true;
        if (CuriosSupport.isTomeEquipped(player)) return true;
        for (ItemStack s : inv.items) {
            if (s.is(ModItems.GUIDE_TOME.get())) return true;
        }
        return false;
    }
}
