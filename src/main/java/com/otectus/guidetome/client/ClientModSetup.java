package com.otectus.guidetome.client;

import com.otectus.guidetome.GuideTome;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * Client-only entrypoint: wires key-mapping registration on the mod bus and exposes NeoForge's
 * built-in configuration screen for Guide Tome's common and client configs.
 */
@Mod(value = GuideTome.MOD_ID, dist = Dist.CLIENT)
public final class ClientModSetup {

    public ClientModSetup(IEventBus modBus, ModContainer container) {
        modBus.addListener(KeyBindings::onRegisterKeyMappings);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
