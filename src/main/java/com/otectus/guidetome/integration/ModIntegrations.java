package com.otectus.guidetome.integration;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.GuideTomeConfig;
import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.api.GuideTomeAPI;
import com.otectus.guidetome.impl.AdapterRegistry;
import com.otectus.guidetome.impl.ItemRefs;
import com.otectus.guidetome.integration.modonomicon.ModonomiconGuideAdapter;
import com.otectus.guidetome.integration.patchouli.PatchouliIntegration;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Central point for registering built-in adapters. Third-party mods should
 * register via {@link GuideTomeAPI#registerAdapter} or IMC rather than adding
 * entries here.
 */
public final class ModIntegrations {

    private ModIntegrations() {}

    /**
     * Set once {@link #setupAll()} has run. Before that point the item registry may not be fully
     * populated and the built-in adapters are not registered yet, so a config load must not try to
     * rebuild the config-derived adapter set.
     */
    private static volatile boolean ready = false;

    public static boolean isReady() {
        return ready;
    }

    public static void setupAll() {
        PatchouliIntegration.setup();
        registerTinkers();
        registerBetterAnimalsPlus();
        registerMca();
        registerImmersiveEngineering();
        registerIntegratedDynamics();
        registerEvilCraft();
        registerModonomicon();
        registerTaggedGuideBooks();
        registerVanillaBooks();
        com.otectus.guidetome.integration.curios.CuriosSupport.setup();
        com.otectus.guidetome.integration.ironsspellbooks.IronsSpellbooksDetector.install();
        applyConfigAdapters();
        ready = true;

        var adapters = GuideTomeAPI.allAdapters();
        String ids = adapters.stream()
                .map(a -> a.systemId().toString())
                .collect(Collectors.joining(", "));
        GuideTome.LOGGER.info("Guide Tome: registered {} guide-book adapter(s): [{}]", adapters.size(), ids);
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
        ResourceLocation itemId = new ResourceLocation("tconstruct", path);
        if (!ItemRefs.exists(itemId)) {
            GuideTome.LOGGER.debug("Tinkers book item missing, skipping: {}", itemId);
            return;
        }
        var adapter = new ItemBasedAdapter(
                new ResourceLocation(GuideTome.MOD_ID, "tinkers/" + path),
                itemId,
                Component.literal(displayName));
        GuideTomeAPI.registerAdapter(adapter);
        GuideTome.LOGGER.info("Registered Tinkers adapter for {}", itemId);
    }

    private static void registerBetterAnimalsPlus() {
        if (!ModList.get().isLoaded("betteranimalsplus")) return;
        registerSimpleBook("betteranimalsplus", "animal_dictionary", "betteranimalsplus");
    }

    /**
     * MCA exposes many lore books ({@code mca:book_*}) plus a few others. Scan the registry
     * rather than hard-coding the list, which varies across MCA versions.
     */
    private static void registerMca() {
        if (!ModList.get().isLoaded("mca")) return;
        int count = 0;
        for (ResourceLocation id : ForgeRegistries.ITEMS.getKeys()) {
            if (!"mca".equals(id.getNamespace())) continue;
            String p = id.getPath();
            if (p.contains("book") || p.contains("family_tree") || p.contains("dictionary")
                    || p.contains("registry")) {
                var item = ItemRefs.resolve(id);
                if (item != null) {
                    GuideTomeAPI.registerAdapter(new McaBookAdapter(
                            new ResourceLocation(GuideTome.MOD_ID, "mca/" + p), id, item.getDescription().copy()));
                    GuideTome.LOGGER.info("Registered mca adapter for {}", id);
                    count++;
                }
            }
        }
        GuideTome.LOGGER.info("Registered {} MCA book adapter(s)", count);
    }

    private static void registerImmersiveEngineering() {
        if (!ModList.get().isLoaded("immersiveengineering")) return;
        // Single-item manual that opens its GUI via use() — ItemBasedAdapter + UseSimulator suffices.
        registerSimpleBook("immersiveengineering", "manual", "immersiveengineering");
    }

    private static void registerIntegratedDynamics() {
        if (!ModList.get().isLoaded("integrateddynamics")) return;
        // Undetectable by name: the guide is "on_the_dynamics_of_integration", with no book keyword.
        registerSimpleBook("integrateddynamics", "on_the_dynamics_of_integration", "integrateddynamics");
    }

    private static void registerEvilCraft() {
        if (!ModList.get().isLoaded("evilcraft")) return;
        // Same CyclopsCore info-book infrastructure as Integrated Dynamics, and equally unnamed.
        registerSimpleBook("evilcraft", "origins_of_darkness", "evilcraft");
    }

    /**
     * Modonomicon 1.20.1 keys every book (generic, colored variants, leaflets, and third-party
     * subclasses) via the {@code "modonomicon:book_id"} NBT tag. Blank untagged template items
     * cannot open any book and are intentionally left unabsorbed.
     */
    private static void registerModonomicon() {
        if (!ModList.get().isLoaded("modonomicon")) return;
        GuideTomeAPI.registerAdapter(new ModonomiconGuideAdapter());
        GuideTome.LOGGER.info("Registered ModonomiconGuideAdapter (NBT-aware)");
    }

    static boolean registerSimpleBook(String namespace, String path, String systemPrefix) {
        ResourceLocation itemId = new ResourceLocation(namespace, path);
        var item = ItemRefs.resolve(itemId);
        if (item == null) {
            GuideTome.LOGGER.debug("{} book item missing, skipping: {}", systemPrefix, itemId);
            return false;
        }
        var adapter = new ItemBasedAdapter(
                new ResourceLocation(GuideTome.MOD_ID, systemPrefix + "/" + path),
                itemId,
                item.getDescription().copy());
        GuideTomeAPI.registerAdapter(adapter);
        GuideTome.LOGGER.info("Registered {} adapter for {}", systemPrefix, itemId);
        return true;
    }

    /**
     * Display/open/extract support for the vanilla book family. The adapter never claims a stack --
     * its identify() is always empty -- so registering it cannot change what ambient absorption
     * takes. It exists so the tome GUI can name, draw and open a vanilla book that the crafting
     * recipe filed, and so extraction can hand the exact item back.
     */
    private static void registerVanillaBooks() {
        GuideTomeAPI.registerAdapter(new VanillaBookAdapter());
        GuideTome.LOGGER.info("Guide Tome: vanilla book adapter registered (display/extract only)");
    }

    private static void registerTaggedGuideBooks() {
        GuideTomeAPI.registerAdapter(
                new TaggedGuideBookAdapter(new ResourceLocation(GuideTome.MOD_ID, "tagged")));
        GuideTome.LOGGER.info("Guide Tome: #guidetome:guide_books tag adapter registered");
    }

    /**
     * Rebuilds every adapter derived from the common config — the {@code extraBookItemIds} entries
     * and the keyword catch-all — and swaps the whole set into the registry atomically.
     *
     * <p>Called from {@link #setupAll()} and again on every common-config load/reload, so those five
     * options behave like the {@code absorbExclusion*} options next to them instead of silently
     * requiring a restart. Because the set is replaced wholesale, turning {@code absorbUnknownBooks}
     * off removes the catch-all and deleting an {@code extraBookItemIds} entry removes its adapter.
     */
    public static void applyConfigAdapters() {
        List<GuideSystemAdapter> built = new java.util.ArrayList<>();
        built.addAll(buildConfigBookAdapters());
        buildHeuristicAdapter().ifPresent(built::add);
        AdapterRegistry.get().setConfigAdapters(built);
    }

    private static java.util.Optional<GuideSystemAdapter> buildHeuristicAdapter() {
        if (!GuideTomeConfig.COMMON.absorbUnknownBooks.get()) {
            GuideTome.LOGGER.info("Guide Tome: keyword catch-all disabled (absorbUnknownBooks=false)");
            return java.util.Optional.empty();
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
        return java.util.Optional.of(new HeuristicBookAdapter(
                new ResourceLocation(GuideTome.MOD_ID, AdapterRegistry.HEURISTIC_PATH),
                keywords, blocklist, blockedNamespaces));
    }

    /**
     * The heuristic's item blocklist: the built-in defaults plus whatever the user configured.
     *
     * <p>Unioned rather than replaced for the same reason {@link
     * com.otectus.guidetome.impl.AbsorptionPolicy#rebuild} unions its own defaults — Forge leaves an
     * existing TOML alone when a later release adds entries, so a pack upgraded from an older
     * version would otherwise silently lose every default added since it was created.
     */
    static Set<ResourceLocation> effectiveBlocklist(Collection<? extends String> configured) {
        Set<ResourceLocation> result = new HashSet<>();
        parseInto(GuideTomeConfig.DEFAULT_BOOK_BLOCKLIST, result);
        if (configured != null) parseInto(configured, result);
        return result;
    }

    /** {@link #effectiveBlocklist} for namespaces. */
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
        List<GuideSystemAdapter> result = new java.util.ArrayList<>();
        List<? extends String> entries = GuideTomeConfig.COMMON.extraBookItemIds.get();
        if (entries == null || entries.isEmpty()) return result;
        for (String raw : entries) {
            ResourceLocation itemId = ResourceLocation.tryParse(raw);
            if (itemId == null) {
                GuideTome.LOGGER.warn("extraBookItemIds: invalid ResourceLocation '{}', skipping", raw);
                continue;
            }
            // ItemRefs, not getValue(): ForgeRegistries.ITEMS returns minecraft:air for an unknown
            // id, so a plain null check would silently register an adapter named "Air".
            var item = ItemRefs.resolve(itemId);
            if (item == null) {
                GuideTome.LOGGER.warn("extraBookItemIds: item '{}' is not registered, skipping", itemId);
                continue;
            }
            String path = itemId.getNamespace() + "/" + itemId.getPath();
            result.add(new ItemBasedAdapter(
                    new ResourceLocation(GuideTome.MOD_ID, AdapterRegistry.CONFIG_PREFIX + path),
                    itemId,
                    item.getDescription().copy()));
            GuideTome.LOGGER.info("Registered config-defined book adapter for {}", itemId);
        }
        return result;
    }
}
