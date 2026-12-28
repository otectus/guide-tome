package com.otectus.guidetome;

import com.mojang.logging.LogUtils;
import com.otectus.guidetome.api.GuideTomeAPI;
import com.otectus.guidetome.capability.ModAttachments;
import com.otectus.guidetome.impl.AbsorptionPolicy;
import com.otectus.guidetome.impl.AdapterRegistry;
import com.otectus.guidetome.impl.ImcHandler;
import com.otectus.guidetome.integration.ModIntegrations;
import com.otectus.guidetome.item.ModDataComponents;
import com.otectus.guidetome.item.ModItems;
import com.otectus.guidetome.network.GuideTomeNetwork;
import com.otectus.guidetome.recipe.ModRecipes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.event.lifecycle.InterModProcessEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;

@Mod(GuideTome.MOD_ID)
public class GuideTome {

    public static final String MOD_ID = "guidetome";
    public static final Logger LOGGER = LogUtils.getLogger();

    public GuideTome(IEventBus modBus, ModContainer container) {
        GuideTomeAPI._installDelegate(AdapterRegistry.get());

        modBus.addListener(this::commonSetup);
        modBus.addListener(this::processImc);
        modBus.addListener(this::onConfigLoadOrReload);
        modBus.addListener(GuideTomeNetwork::register);

        ModDataComponents.register(modBus);
        ModAttachments.register(modBus);
        ModItems.register(modBus);
        ModRecipes.register(modBus);

        container.registerConfig(ModConfig.Type.COMMON, GuideTomeConfig.COMMON_SPEC);
        // Per-player display preferences. Registered on both sides: a CLIENT spec is a no-op on a
        // dedicated server, and registering it unconditionally keeps the class free of side-dependent
        // branching.
        container.registerConfig(ModConfig.Type.CLIENT, GuideTomeConfig.CLIENT_SPEC);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(ModIntegrations::setupAll);
        LOGGER.info("Guide Tome common setup complete");
    }

    private void processImc(final InterModProcessEvent event) {
        ImcHandler.processImc(event);
    }

    private void onConfigLoadOrReload(final ModConfigEvent event) {
        if (event.getConfig().getSpec() != GuideTomeConfig.COMMON_SPEC) return;
        // ModConfigEvent fires on NeoForge's config-watcher thread. Run both policy and adapter
        // rebuilds as one server-thread task so an absorption landing between them cannot observe
        // a split configuration and item-registry reads stay on the server thread.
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
