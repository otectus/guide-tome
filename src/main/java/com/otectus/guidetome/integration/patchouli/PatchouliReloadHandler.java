package com.otectus.guidetome.integration.patchouli;

import com.otectus.guidetome.GuideTome;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

@EventBusSubscriber(modid = GuideTome.MOD_ID)
public final class PatchouliReloadHandler {

    private PatchouliReloadHandler() {}

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        if (!PatchouliGuideAdapter.isAvailable()) return;
        PatchouliGuideAdapter.invalidateCustomItemMap();
        PatchouliGuideAdapter.prewarmCustomItemMap();
    }
}
