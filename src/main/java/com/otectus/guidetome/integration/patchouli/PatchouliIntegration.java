package com.otectus.guidetome.integration.patchouli;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.GuideTomeAPI;
import net.minecraftforge.fml.ModList;

public final class PatchouliIntegration {

    private PatchouliIntegration() {}

    public static void setup() {
        if (!ModList.get().isLoaded("patchouli")) {
            GuideTome.LOGGER.debug("Patchouli not loaded — skipping PatchouliGuideAdapter registration");
            return;
        }
        PatchouliGuideAdapter.tryInit();
        if (PatchouliGuideAdapter.isAvailable()) {
            GuideTomeAPI.registerAdapter(new PatchouliGuideAdapter());
            GuideTome.LOGGER.info("Registered PatchouliGuideAdapter");
        } else {
            GuideTome.LOGGER.warn("Patchouli present but API reflection failed");
        }
    }
}
