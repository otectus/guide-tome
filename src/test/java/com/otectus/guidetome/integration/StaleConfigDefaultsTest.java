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
    }

    @Test
    void anEmptyConfigStillBlocksTheVanillaBookFamily() {
        Set<ResourceLocation> blocklist = ModIntegrations.effectiveBlocklist(List.of());
        for (String id : List.of("minecraft:book", "minecraft:writable_book", "minecraft:written_book",
                "minecraft:enchanted_book", "minecraft:knowledge_book", "magicnpcs:school_tome")) {
            assertTrue(blocklist.contains(new ResourceLocation(id)), id + " must stay blocked");
        }
    }

    @Test
    void magicNpcsSchoolTomeIsRejectedByDefaultHeuristicBlocklist() {
        HeuristicBookAdapter adapter = new HeuristicBookAdapter(
                new ResourceLocation("guidetome", "heuristic"),
                GuideTomeConfig.DEFAULT_BOOK_KEYWORDS,
                ModIntegrations.effectiveBlocklist(List.of()),
                ModIntegrations.effectiveBlockedNamespaces(List.of()));
        net.minecraft.world.item.ItemStack plain = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PAPER);

        assertTrue(adapter.classify(new ResourceLocation("magicnpcs", "school_tome"), plain).isEmpty(),
                "magicnpcs:school_tome is a functional NPC-interaction tool and must never be absorbed");
        // Pure right-click GUI companion guides remain absorbable.
        assertTrue(adapter.classify(new ResourceLocation("mcacrime", "field_guide"), plain).isPresent(),
                "mcacrime:field_guide opens a pure GUI via use() and remains absorbable");
        assertTrue(adapter.classify(new ResourceLocation("mcaactivities", "activity_journal"), plain).isPresent(),
                "mcaactivities:activity_journal opens a pure GUI via use() and remains absorbable");
    }

    @Test
    void userEntriesAreUnionedWithTheDefaults() {
        Set<String> namespaces = ModIntegrations.effectiveBlockedNamespaces(List.of("somemod"));
        assertTrue(namespaces.contains("somemod"));
        assertTrue(namespaces.contains("irons_spellbooks"));

        Set<ResourceLocation> blocklist = ModIntegrations.effectiveBlocklist(List.of("somemod:tome"));
        assertTrue(blocklist.contains(new ResourceLocation("somemod", "tome")));
        assertTrue(blocklist.contains(new ResourceLocation("minecraft", "book")));
    }

    @Test
    void knowledgeIsNotADocumentationKeyword() {
        // It would claim one-use learning scrolls named "knowledge_scroll" and the like.
        assertFalse(GuideTomeConfig.DEFAULT_BOOK_KEYWORDS.contains("knowledge"));
    }
}
