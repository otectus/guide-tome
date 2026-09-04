package com.otectus.guidetome.impl;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.api.ImcBook;
import com.otectus.guidetome.api.ImcMethods;
import com.otectus.guidetome.api.GuideTomeAPI;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.InterModComms;
import net.minecraftforge.fml.event.lifecycle.InterModProcessEvent;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class ImcHandler {

    private static final ResourceLocation STATIC_SYSTEM =
            new ResourceLocation(GuideTome.MOD_ID, "imc_static");

    private static final StaticAdapter STATIC_ADAPTER = new StaticAdapter();
    private static boolean staticRegistered = false;

    private ImcHandler() {}

    public static void processImc(InterModProcessEvent event) {
        event.getIMCStream(ImcMethods.REGISTER_ADAPTER::equals).forEach(msg -> {
            try {
                Object payload = msg.messageSupplier().get();
                if (payload instanceof GuideSystemAdapter adapter) {
                    GuideTomeAPI.registerAdapter(adapter);
                    GuideTome.LOGGER.info("IMC registered adapter {} from {}", adapter.systemId(), msg.senderModId());
                } else {
                    GuideTome.LOGGER.warn("IMC register_adapter from {} sent non-adapter payload {}",
                            msg.senderModId(), payload);
                }
            } catch (Throwable t) {
                GuideTome.LOGGER.error("IMC register_adapter from {} failed", msg.senderModId(), t);
            }
        });

        event.getIMCStream(ImcMethods.REGISTER_BOOK::equals).forEach(msg -> {
            try {
                Object payload = msg.messageSupplier().get();
                if (payload instanceof ImcBook book) {
                    ensureStaticRegistered();
                    STATIC_ADAPTER.add(book.key(), book.openWith() == null ? ItemStack.EMPTY : book.openWith());
                } else if (payload instanceof BookKey key) {
                    ensureStaticRegistered();
                    STATIC_ADAPTER.add(key, ItemStack.EMPTY);
                } else {
                    GuideTome.LOGGER.warn("IMC register_book from {} sent unsupported payload {}",
                            msg.senderModId(), payload);
                }
            } catch (Throwable t) {
                GuideTome.LOGGER.error("IMC register_book from {} failed", msg.senderModId(), t);
            }
        });
    }

    public static void sendSelfTest(String senderModId, BookKey key) {
        InterModComms.sendTo(senderModId, GuideTome.MOD_ID, ImcMethods.REGISTER_BOOK, () -> key);
    }

    private static void ensureStaticRegistered() {
        if (!staticRegistered) {
            GuideTomeAPI.registerAdapter(STATIC_ADAPTER);
            staticRegistered = true;
        }
    }

    private static final class StaticAdapter implements GuideSystemAdapter {
        private final ConcurrentHashMap<BookKey, ItemStack> icons = new ConcurrentHashMap<>();

        void add(BookKey key, ItemStack icon) {
            // Copy on the way in: the sending mod keeps a reference to the stack it handed us.
            icons.put(key, icon == null ? ItemStack.EMPTY : icon.copy());
        }

        @Override
        public ResourceLocation systemId() {
            return STATIC_SYSTEM;
        }

        @Override
        public Optional<BookKey> identify(ItemStack stack) {
            return Optional.empty();
        }

        @Override
        public void open(BookKey key, Player clientPlayer) {
            ItemStack opener = icons.get(key);
            if (opener != null && !opener.isEmpty()) {
                // The mod supplied an item to open with — replay its use() client-side.
                UseSimulator.simulateClientUse(opener.copy(), clientPlayer);
                return;
            }
            clientPlayer.displayClientMessage(
                    Component.translatable("guidetome.static_book", key.bookId().toString()), false);
        }

        @Override
        public void openServer(BookKey key, ServerPlayer serverPlayer) {
            ItemStack opener = icons.get(key);
            if (opener != null && !opener.isEmpty()) {
                UseSimulator.simulateServerUse(opener.copy(), serverPlayer);
            }
            // No registered opener: open() shows a client message, nothing to do server-side.
        }

        @Override
        public boolean supportsBulkEnumeration() {
            return true;
        }

        @Override
        public java.util.Collection<BookKey> enumerateAll() {
            // Snapshot, not the live keySet: the map is mutable internal state.
            return java.util.List.copyOf(icons.keySet());
        }

        @Override
        public ItemStack displayIcon(BookKey key) {
            ItemStack icon = icons.get(key);
            return icon == null || icon.isEmpty() ? ItemStack.EMPTY : icon.copy();
        }
    }
}
