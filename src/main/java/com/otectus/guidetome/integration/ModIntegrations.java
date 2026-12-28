package com.otectus.guidetome.integration;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.GuideTomeConfig;
import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.api.GuideTomeAPI;
import com.otectus.guidetome.impl.AdapterRegistry;
import com.otectus.guidetome.impl.ItemRefs;
import com.otectus.guidetome.integration.curios.CuriosSupport;
import com.otectus.guidetome.integration.guideme.GuideMeIntegration;
import com.otectus.guidetome.integration.ironsspellbooks.IronsSpellbooksDetector;
import com.otectus.guidetome.integration.modonomicon.ModonomiconIntegration;
import com.otectus.guidetome.integration.patchouli.PatchouliIntegration;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Central point for registering built-in adapters. Third-party mods should register via
 * {@link GuideTomeAPI#registerAdapter} or IMC rather than adding entries here.
 */
public final class ModIntegrations {

    private ModIntegrations() {}

    private static volatile boolean ready = false;

    public static boolean isReady() {
        return ready;
    }

    public static void setupAll() {
        PatchouliIntegration.setup();
        GuideMeIntegration.setup();
        ModonomiconIntegration.setup();
        registerArsNouveau();
        registerTinkers();
        registerMca();
        registerImmersiveEngineering();
        registerIntegratedDynamics();
        registerEvilCraft();
        registerTaggedGuideBooks();
        registerVanillaBooks();
        CuriosSupport.setup();
        IronsSpellbooksDetector.install();
        applyConfigAdapters();
        ready = true;

        var adapters = GuideTomeAPI.allAdapters();
        String ids = adapters.stream()
                .map(a -> a.systemId().toString())
                .collect(Collectors.joining(", "));
        GuideTome.LOGGER.info("Guide Tome: registered {} guide-book adapter(s): [{}]", adapters.size(), ids);
    }

    /**
     * In Minecraft 1.21.1 (Ars Nouveau 5.x), the Worn Notebook migrated off Patchouli to Ars
     * Nouveau's own built-in documentation UI ({@code WornNotebook#use}). Because
     * {@code ars_nouveau} stays in {@code bookBlocklistMods} to protect spell books from the
     * heuristic, register {@code ars_nouveau:worn_notebook} explicitly at priority 100.
     */
    private static void registerArsNouveau() {
        if (!ModList.get().isLoaded("ars_nouveau")) return;
        registerSimpleBook("ars_nouveau", "worn_notebook", "ars_nouveau");
    }

    private static void registerTinkers() {
        if (!ModList.get().isLoaded("tconstruct")) return;
        registerTinkersBook("materials_and_you", "Materials and You");
        registerTinkersBook("puny_smelting", "Puny Smelting");
        registerTinkersBook("mighty_smelting", "Mighty Smelting");
        registerTinkersBook("fantastic_foundry", "Fantastic Foundry");
        registerTinkersBook("encyclopedia", "Encyclopedia of Tinkering");
        registerTinkersBook("tinkers_gadgetry", "Tinkers' Gadgetry");
    }

    private static void registerTinkersBook(String path, String displayName) {
        ResourceLocation itemId = ResourceLocation.fromNamespaceAndPath("tconstruct", path);
        if (!ItemRefs.exists(itemId)) {
            GuideTome.LOGGER.debug("Tinkers book item missing, skipping: {}", itemId);
            return;
        }
        var adapter = new ItemBasedAdapter(
                GuideTome.id("tinkers/" + path),
                itemId,
                Component.literal(displayName));
        GuideTomeAPI.registerAdapter(adapter);
        GuideTome.LOGGER.info("Registered Tinkers adapter for {}", itemId);
    }

    /**
     * MCA exposes many lore books ({@code mca:book_*}) plus a few others. Scan the registry rather
     * than hard-coding the list, which varies across MCA versions.
     */
    private static void registerMca() {
        if (!ModList.get().isLoaded("mca")) return;
        int count = 0;
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (!"mca".equals(id.getNamespace())) continue;
            String p = id.getPath();
            if (p.contains("book") || p.contains("family_tree") || p.contains("dictionary")
                    || p.contains("registry")) {
                var item = ItemRefs.resolve(id);
                if (item != null) {
                    GuideTomeAPI.registerAdapter(new McaBookAdapter(
                            GuideTome.id("mca/" + p), id, item.getDescription().copy()));
                    GuideTome.LOGGER.info("Registered mca adapter for {}", id);
                    count++;
                }
            }
        }
        GuideTome.LOGGER.info("Registered {} MCA book adapter(s)", count);
    }

    private static void registerImmersiveEngineering() {
        if (!ModList.get().isLoaded("immersiveengineering")) return;
        registerSimpleBook("immersiveengineering", "manual", "immersiveengineering");
    }

    private static void registerIntegratedDynamics() {
        if (!ModList.get().isLoaded("integrateddynamics")) return;
        registerSimpleBook("integrateddynamics", "on_the_dynamics_of_integration", "integrateddynamics");
    }

    private static void registerEvilCraft() {
        if (!ModList.get().isLoaded("evilcraft")) return;
        registerSimpleBook("evilcraft", "origins_of_darkness", "evilcraft");
    }

    public static boolean registerSimpleBook(String namespace, String path, String systemPrefix) {
        ResourceLocation itemId = ResourceLocation.fromNamespaceAndPath(namespace, path);
        var item = ItemRefs.resolve(itemId);
        if (item == null) {
            GuideTome.LOGGER.debug("{} book item missing, skipping: {}", systemPrefix, itemId);
            return false;
        }
        var adapter = new ItemBasedAdapter(
                GuideTome.id(systemPrefix + "/" + path),
                itemId,
                item.getDescription().copy());
        GuideTomeAPI.registerAdapter(adapter);
        GuideTome.LOGGER.info("Registered {} adapter for {}", systemPrefix, itemId);
        return true;
    }

    private static void registerVanillaBooks() {
        GuideTomeAPI.registerAdapter(new VanillaBookAdapter());
        GuideTome.LOGGER.info("Guide Tome: vanilla book adapter registered (display/extract only)");
    }

    private static void registerTaggedGuideBooks() {
        GuideTomeAPI.registerAdapter(new TaggedGuideBookAdapter(GuideTome.id("tagged")));
        GuideTome.LOGGER.info("Guide Tome: #guidetome:guide_books tag adapter registered");
    }

    public static void applyConfigAdapters() {
        List<GuideSystemAdapter> built = new ArrayList<>();
        built.addAll(buildConfigBookAdapters());
        buildHeuristicAdapter().ifPresent(built::add);
        AdapterRegistry.get().setConfigAdapters(built);
    }

    private static Optional<GuideSystemAdapter> buildHeuristicAdapter() {
        if (!GuideTomeConfig.COMMON.absorbUnknownBooks.get()) {
            GuideTome.LOGGER.info("Guide Tome: keyword catch-all disabled (absorbUnknownBooks=false)");
            return Optional.empty();
        }
        List<String> keywords = GuideTomeConfig.COMMON.bookKeywords.get().stream()
                .map(s -> s.toLowerCase(Locale.ROOT))
                .filter(s -> !s.isBlank())
                .collect(Collectors.toList());
        Set<ResourceLocation> blocklist = effectiveBlocklist(GuideTomeConfig.COMMON.bookBlocklist.get());
        Set<String> blockedNamespaces =
                effectiveBlockedNamespaces(GuideTomeConfig.COMMON.bookBlocklistMods.get());
        GuideTome.LOGGER.info("Guide Tome: keyword catch-all active ({} keyword(s), {} item(s) + {} mod(s) blocked)",
                keywords.size(), blocklist.size(), blockedNamespaces.size());
        return Optional.of(new HeuristicBookAdapter(
                GuideTome.id(AdapterRegistry.HEURISTIC_PATH),
                keywords, blocklist, blockedNamespaces));
    }

    static Set<ResourceLocation> effectiveBlocklist(Collection<? extends String> configured) {
        Set<ResourceLocation> result = new HashSet<>();
        parseInto(GuideTomeConfig.DEFAULT_BOOK_BLOCKLIST, result);
        if (configured != null) parseInto(configured, result);
        return result;
    }

    static Set<String> effectiveBlockedNamespaces(Collection<? extends String> configured) {
        Set<String> result = new HashSet<>(GuideTomeConfig.DEFAULT_BOOK_BLOCKLIST_MODS);
        if (configured != null) result.addAll(configured);
        result.removeIf(s -> s == null || s.isBlank());
        return result;
    }

    private static void parseInto(Collection<? extends String> raws, Set<ResourceLocation> into) {
        for (String raw : raws) {
            ResourceLocation rl = raw == null ? null : ResourceLocation.tryParse(raw);
            if (rl == null) {
                GuideTome.LOGGER.warn("bookBlocklist: invalid ResourceLocation '{}', skipping", raw);
            } else {
                into.add(rl);
            }
        }
    }

    private static List<GuideSystemAdapter> buildConfigBookAdapters() {
        List<GuideSystemAdapter> result = new ArrayList<>();
        List<? extends String> entries = GuideTomeConfig.COMMON.extraBookItemIds.get();
        if (entries == null || entries.isEmpty()) return result;
        for (String raw : entries) {
            ResourceLocation itemId = ResourceLocation.tryParse(raw);
            if (itemId == null) {
                GuideTome.LOGGER.warn("extraBookItemIds: invalid ResourceLocation '{}', skipping", raw);
                continue;
            }
            var item = ItemRefs.resolve(itemId);
            if (item == null) {
                GuideTome.LOGGER.warn("extraBookItemIds: item '{}' is not registered, skipping", itemId);
                continue;
            }
            String path = itemId.getNamespace() + "/" + itemId.getPath();
            result.add(new ItemBasedAdapter(
                    GuideTome.id(AdapterRegistry.CONFIG_PREFIX + path),
                    itemId,
                    item.getDescription().copy()));
            GuideTome.LOGGER.info("Registered config-defined book adapter for {}", itemId);
        }
        return result;
    }
}
