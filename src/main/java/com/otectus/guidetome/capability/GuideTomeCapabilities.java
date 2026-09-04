package com.otectus.guidetome.capability;

import com.otectus.guidetome.api.IGuideTomeData;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;

import java.util.Optional;

public final class GuideTomeCapabilities {

    public static final Capability<IGuideTomeData> PLAYER_DATA =
            CapabilityManager.get(new CapabilityToken<>() {});

    private GuideTomeCapabilities() {}

    public static void register(RegisterCapabilitiesEvent event) {
        event.register(IGuideTomeData.class);
    }

    public static Optional<IGuideTomeData> get(Player player) {
        return player.getCapability(PLAYER_DATA).resolve();
    }
}
