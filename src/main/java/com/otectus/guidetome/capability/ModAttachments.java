package com.otectus.guidetome.capability;

import com.otectus.guidetome.GuideTome;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Player data attachment replacing the Forge 1.20.1 {@code guidetome:player_data} capability.
 *
 * <p>Preserves the exact registry path ({@code guidetome:player_data}), persists via
 * {@link GuideTomeData}'s {@code INBTSerializable<CompoundTag>} implementation, copies across death
 * ({@code copyOnDeath()}), and uses a direct in-memory copy handler rather than round-tripping
 * through NBT on player clone.
 */
public final class ModAttachments {

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, GuideTome.MOD_ID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<GuideTomeData>> PLAYER_DATA =
            ATTACHMENT_TYPES.register("player_data", () -> AttachmentType.serializable(GuideTomeData::new)
                    .copyOnDeath()
                    .copyHandler((oldData, holder, provider) -> {
                        GuideTomeData copy = new GuideTomeData();
                        copy.copyFrom(oldData);
                        return copy;
                    })
                    .build());

    private ModAttachments() {}

    public static void register(IEventBus modBus) {
        ATTACHMENT_TYPES.register(modBus);
    }
}
