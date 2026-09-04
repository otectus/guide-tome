package com.otectus.guidetome;

import com.mojang.logging.LogUtils;
import com.otectus.guidetome.api.GuideTomeAPI;
import com.otectus.guidetome.capability.GuideTomeCapabilities;
import com.otectus.guidetome.impl.AdapterRegistry;
import com.otectus.guidetome.impl.AbsorptionPolicy;
import com.otectus.guidetome.impl.ImcHandler;
import com.otectus.guidetome.integration.ModIntegrations;
import com.otectus.guidetome.item.ModItems;
import com.otectus.guidetome.network.GuideTomeNetwork;
import com.otectus.guidetome.recipe.ModRecipes;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.server.ServerLifecycleHooks;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.event.lifecycle.InterModProcessEvent;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(GuideTome.MOD_ID)
public class GuideTome {

    public static final String MOD_ID = "guidetome";
    public static final Logger LOGGER = LogUtils.getLogger();

    public GuideTome() {
        GuideTomeAPI._installDelegate(AdapterRegistry.get());

        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(this::commonSetup);
        modBus.addListener(this::processImc);
        modBus.addListener(this::onConfigLoadOrReload);
        modBus.addListener(GuideTomeCapabilities::register);

        ModItems.register(modBus);
        ModRecipes.register(modBus);

        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, GuideTomeConfig.COMMON_SPEC);
        // Per-player display preferences. Registered on both sides: a CLIENT spec is a no-op on a
        // dedicated server, and registering it unconditionally keeps the class free of side-dependent
        // branching.
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, GuideTomeConfig.CLIENT_SPEC);

        MinecraftForge.EVENT_BUS.register(this);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            GuideTomeNetwork.register();
            ModIntegrations.setupAll();
        });
        LOGGER.info("Guide Tome common setup complete");
    }

    private void processImc(final InterModProcessEvent event) {
        ImcHandler.processImc(event);
    }

    private void onConfigLoadOrReload(final ModConfigEvent event) {
        if (event.getConfig().getSpec() != GuideTomeConfig.COMMON_SPEC) return;
        // ModConfigEvent fires on Forge's config-watcher thread. The exclusion policy and the
        // config-derived adapters are each individually safe to swap, but they are two separate
        // publishes: an absorption landing between them would evaluate new exclusion lists against
        // the old heuristic snapshot. Running both as one server-thread task closes that window and
        // also keeps the item-registry reads inside applyConfigAdapters() on the server thread.
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && !server.isSameThread()) {
            server.execute(this::rebuildFromConfig);
        } else {
            rebuildFromConfig();
        }
    }

    private void rebuildFromConfig() {
        AbsorptionPolicy.rebuildFromConfig();
        // Also rebuild the adapters that snapshot config values (extraBookItemIds,
        // absorbUnknownBooks, bookKeywords, bookBlocklist, bookBlocklistMods) so they honour a
        // reload like the exclusion lists do. Skipped before common setup: the item registry may
        // not be populated yet and setupAll() performs the first build itself.
        if (ModIntegrations.isReady()) {
            try {
                ModIntegrations.applyConfigAdapters();
            } catch (Throwable t) {
                LOGGER.error("Guide Tome: failed to rebuild config-derived adapters on config reload", t);
            }
        }
    }
}
