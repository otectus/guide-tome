package com.otectus.guidetome;

import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.impl.AbsorptionPolicy;
import com.otectus.guidetome.impl.AdapterRegistry;
import com.otectus.guidetome.impl.TomeCraftingMatcher;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end proof that the functional gate sits <em>before</em> every adapter: an adapter that
 * claims everything — a datapack entry, an IMC registration, a mis-tagged item — still cannot get a
 * functional item absorbed, through ambient identification, through crafting, or by a player who
 * deliberately extracted it first.
 */
class FunctionalSafetyTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final ResourceLocation GREEDY = ResourceLocation.fromNamespaceAndPath("guidetome", "config/greedy");

    /** Claims every non-empty stack — the worst case the gate has to survive. */
    private record AlwaysMatchAdapter(ResourceLocation systemId) implements GuideSystemAdapter {
        @Override public int priority() { return 900; }
        @Override public Optional<BookKey> identify(ItemStack stack) {
            return Optional.of(new BookKey(systemId, ResourceLocation.fromNamespaceAndPath("test", "matched")));
        }
        @Override public void open(BookKey key, Player clientPlayer) { }
    }

    @BeforeEach
    void registerGreedyAdapter() {
        AdapterRegistry.get().setConfigAdapters(List.of(new AlwaysMatchAdapter(GREEDY)));
    }

    /** The registry is a process-wide singleton; Gradle runs every test class in one JVM. */
    @AfterEach
    void clearGreedyAdapter() {
        AdapterRegistry.get().setConfigAdapters(List.of());
        AdapterRegistry.get().unregisterAdapter(GREEDY);
    }

    private static ItemStack sword() {
        return new ItemStack(Items.IRON_SWORD);
    }

    @Test
    void aFunctionalItemIsExcludedByThePolicy() {
        AbsorptionPolicy.Decision decision = AbsorptionPolicy.evaluate(sword());
        assertTrue(decision.excluded());
        assertEquals(AbsorptionPolicy.Reason.FUNCTIONAL_ITEM, decision.reason());
    }

    @Test
    void anExtractionMarkerDoesNotUnlockAFunctionalItemForCrafting() {
        // evaluate() reports EXTRACTED first and short-circuits; the explicit-action gate must
        // re-evaluate an unmarked copy or crafting would swallow the sword.
        ItemStack marked = sword();
        AbsorptionPolicy.markExtracted(marked);
        assertTrue(AbsorptionPolicy.isExcludedForExplicitAction(marked));
    }

    @Test
    void noAdapterCanClaimAFunctionalItem() {
        assertTrue(AdapterRegistry.get().identify(sword()).isEmpty());
        assertTrue(AdapterRegistry.get().identifyForExplicitAction(sword()).isEmpty());
    }

    @Test
    void craftingRejectsAGridHoldingAFunctionalItem() {
        Predicate<ItemStack> isTome = stack -> stack.is(Items.NETHER_STAR);
        List<ItemStack> slots = grid(new ItemStack(Items.NETHER_STAR), sword());
        assertTrue(TomeCraftingMatcher.scan(slots, isTome, TomeCraftingMatcher::resolveBook).isEmpty(),
                "one unabsorbable ingredient rejects the whole grid");
    }

    @Test
    void anOrdinaryBookClaimedByTheAdapterIsStillAllowed() {
        assertFalse(AbsorptionPolicy.isExcluded(new ItemStack(Items.BOOK)));
        assertEquals(GREEDY, AdapterRegistry.get().identify(new ItemStack(Items.BOOK))
                .orElseThrow().systemId());
    }

    private static List<ItemStack> grid(ItemStack... stacks) {
        List<ItemStack> slots = new ArrayList<>(List.of(stacks));
        while (slots.size() < 9) slots.add(ItemStack.EMPTY);
        return slots;
    }
}
