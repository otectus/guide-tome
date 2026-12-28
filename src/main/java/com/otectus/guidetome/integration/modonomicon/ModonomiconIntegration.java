package com.otectus.guidetome.integration.modonomicon;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.GuideTomeAPI;
import net.neoforged.fml.ModList;

public final class ModonomiconIntegration {

    private ModonomiconIntegration() {}

    public static void setup() {
        if (!ModList.get().isLoaded("modonomicon")) {
            GuideTome.LOGGER.debug("Modonomicon not loaded — skipping ModonomiconGuideAdapter registration");
            return;
        }
        // Every Modonomicon book (generic modonomicon, colored variants, leaflets, and third-party
        // ModonomiconItem subclasses) requires the modonomicon:book_id DataComponent to open.
        // Blank template items without modonomicon:book_id cannot open any book and are intentionally
        // left unabsorbed.
        GuideTomeAPI.registerAdapter(new ModonomiconGuideAdapter());
        GuideTome.LOGGER.info("Registered ModonomiconGuideAdapter (component-aware)");
    }
}
