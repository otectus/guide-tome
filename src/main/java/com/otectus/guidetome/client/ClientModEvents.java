package com.otectus.guidetome.client;

import com.otectus.guidetome.GuideTome;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client MOD-bus event subscribers, kept separate from Forge-bus {@link KeyBindings}. */
@Mod.EventBusSubscriber(modid = GuideTome.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientModEvents {

    private ClientModEvents() {}

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(KeyBindings.OPEN_TOME);
    }
}
