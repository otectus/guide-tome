package com.otectus.guidetome.integration.guideme;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.GuideTomeAPI;
import net.neoforged.fml.ModList;

public final class GuideMeIntegration {

    private GuideMeIntegration() {}

    public static void setup() {
        if (!ModList.get().isLoaded("guideme")) {
            GuideTome.LOGGER.debug("GuideME not loaded — skipping GuideMeAdapter registration");
            return;
        }
        GuideTomeAPI.registerAdapter(new GuideMeAdapter());
        GuideTome.LOGGER.info("Registered GuideMeAdapter");
    }
}
