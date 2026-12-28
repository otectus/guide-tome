package com.otectus.guidetome.integration;

import com.otectus.guidetome.GuideTomeConfig;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Forge never rewrites an existing TOML when a later release adds defaults, so a pack created on an
 * older version carries a config that is missing every entry added since. The heuristic blocklists
 * must therefore be the union of the defaults and the user's list, not the user's list alone.
 */
class StaleConfigDefaultsTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void anEmptyConfigStillBlocksTheDefaultNamespaces() {
        Set<String> namespaces = ModIntegrations.effectiveBlockedNamespaces(List.of());
        assertTrue(namespaces.contains("irons_spellbooks"));
        assertTrue(namespaces.contains("ars_nouveau"));
        assertTrue(namespaces.contains("scriptor"));
        assertTrue(namespaces.contains("rpg_lore"));
        assertTrue(namespaces.contains("occultism"));
    }

    @Test
    void anEmptyConfigStillBlocksTheVanillaBookFamily() {
        Set<ResourceLocation> blocklist = ModIntegrations.effectiveBlocklist(List.of());
        for (String id : List.of("minecraft:book", "minecraft:writable_book", "minecraft:written_book",
                "minecraft:enchanted_book", "minecraft:knowledge_book", "magicnpcs:school_tome")) {
            assertTrue(blocklist.contains(ResourceLocation.parse(id)), id + " must stay blocked");
        }
    }

    @Test
    void magicNpcsSchoolTomeAndRpgLoreAreRejectedByDefaults() {
        HeuristicBookAdapter adapter = new HeuristicBookAdapter(
                ResourceLocation.fromNamespaceAndPath("guidetome", "heuristic"),
                GuideTomeConfig.DEFAULT_BOOK_KEYWORDS,
                ModIntegrations.effectiveBlocklist(List.of()),
                ModIntegrations.effectiveBlockedNamespaces(List.of()));
        net.minecraft.world.item.ItemStack plain = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PAPER);

        assertTrue(adapter.classify(ResourceLocation.fromNamespaceAndPath("magicnpcs", "school_tome"), plain).isEmpty(),
                "magicnpcs:school_tome is a functional NPC-interaction tool and must never be absorbed");
        assertTrue(adapter.classify(ResourceLocation.fromNamespaceAndPath("rpg_lore", "lore_book"), plain).isEmpty(),
                "rpg_lore:lore_book is collected lore and must not be conflated with guidebooks");
        assertTrue(adapter.classify(ResourceLocation.fromNamespaceAndPath("rpg_lore", "lore_codex"), plain).isEmpty(),
                "rpg_lore:lore_codex is RPG Lore's own codex and must not be absorbed");
        // Occultism spirit binding/calling/taboo books are functional ritual gear, not guides;
        // occultism:dictionary_of_spirits is claimed at priority 100 by ModonomiconGuideAdapter.
        assertTrue(adapter.classify(ResourceLocation.fromNamespaceAndPath("occultism", "book_of_binding_foliot"), plain).isEmpty());
        assertTrue(adapter.classify(ResourceLocation.fromNamespaceAndPath("occultism", "book_of_calling_foliot_lumberjack"), plain).isEmpty());
        assertTrue(adapter.classify(ResourceLocation.fromNamespaceAndPath("occultism", "taboo_book"), plain).isEmpty());
        // Blank component-keyed template items without a book/guide id must not fall through to the heuristic.
        assertTrue(adapter.classify(ResourceLocation.fromNamespaceAndPath("patchouli", "guide_book"), plain).isEmpty());
        assertTrue(adapter.classify(ResourceLocation.fromNamespaceAndPath("guideme", "guide"), plain).isEmpty());
        assertTrue(adapter.classify(ResourceLocation.fromNamespaceAndPath("modonomicon", "modonomicon"), plain).isEmpty());
        // Pure right-click GUI companion guides remain absorbable.
        assertTrue(adapter.classify(ResourceLocation.fromNamespaceAndPath("mcacrime", "field_guide"), plain).isPresent(),
                "mcacrime:field_guide opens a pure GUI via use() and remains absorbable");
        assertTrue(adapter.classify(ResourceLocation.fromNamespaceAndPath("mcaactivities", "activity_journal"), plain).isPresent(),
                "mcaactivities:activity_journal opens a pure GUI via use() and remains absorbable");
    }

    @Test
    void userEntriesAreUnionedWithTheDefaults() {
        Set<String> namespaces = ModIntegrations.effectiveBlockedNamespaces(List.of("somemod"));
        assertTrue(namespaces.contains("somemod"));
        assertTrue(namespaces.contains("irons_spellbooks"));

        Set<ResourceLocation> blocklist = ModIntegrations.effectiveBlocklist(List.of("somemod:tome"));
        assertTrue(blocklist.contains(ResourceLocation.fromNamespaceAndPath("somemod", "tome")));
        assertTrue(blocklist.contains(ResourceLocation.fromNamespaceAndPath("minecraft", "book")));
    }

    @Test
    void knowledgeIsNotADocumentationKeyword() {
        // It would claim one-use learning scrolls named "knowledge_scroll" and the like.
        assertFalse(GuideTomeConfig.DEFAULT_BOOK_KEYWORDS.contains("knowledge"));
    }
}
