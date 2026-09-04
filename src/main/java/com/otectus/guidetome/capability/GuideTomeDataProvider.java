package com.otectus.guidetome.capability;

import com.otectus.guidetome.api.IGuideTomeData;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class GuideTomeDataProvider implements ICapabilitySerializable<CompoundTag> {

    public static final ResourceLocation IDENTIFIER =
            new ResourceLocation("guidetome", "player_data");

    private final GuideTomeData data = new GuideTomeData();
    private final LazyOptional<IGuideTomeData> optional = LazyOptional.of(() -> data);

    @NotNull
    @Override
    public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == GuideTomeCapabilities.PLAYER_DATA) {
            return optional.cast();
        }
        return LazyOptional.empty();
    }

    public void invalidate() {
        optional.invalidate();
    }

    @Override
    public CompoundTag serializeNBT() {
        return data.serializeNBT();
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        data.deserializeNBT(nbt);
    }
}
