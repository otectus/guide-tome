package com.otectus.guidetome.item;

import com.otectus.guidetome.GuideTome;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Unit;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Custom item data components replacing the legacy 1.20.1 root NBT markers.
 *
 * <ul>
 *   <li>{@link #EXTRACTED} ({@code guidetome:extracted}) — persistent marker placed on extracted or
 *       copied books so automatic sweeps never reabsorb them, synced so the client tooltip renders.</li>
 *   <li>{@link #VIRTUAL} ({@code guidetome:virtual}) — transient marker placed on synthetic stacks
 *       created by {@link com.otectus.guidetome.impl.UseSimulator} so absorption/safety hooks ignore
 *       them. Deliberately non-persistent so a leaked synthetic stack can never pollute a save.</li>
 * </ul>
 */
public final class ModDataComponents {

    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, GuideTome.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Unit>> EXTRACTED =
            DATA_COMPONENTS.registerComponentType("extracted", builder -> builder
                    .persistent(Unit.CODEC)
                    .networkSynchronized(StreamCodec.unit(Unit.INSTANCE)));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Unit>> VIRTUAL =
            DATA_COMPONENTS.registerComponentType("virtual", builder -> builder
                    .networkSynchronized(StreamCodec.unit(Unit.INSTANCE)));

    private ModDataComponents() {}

    public static void register(IEventBus modBus) {
        DATA_COMPONENTS.register(modBus);
    }
}
