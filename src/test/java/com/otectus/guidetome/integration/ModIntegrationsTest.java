package com.otectus.guidetome.integration;

import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.api.GuideTomeAPI;
import com.otectus.guidetome.impl.AdapterRegistry;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ModIntegrations#registerSimpleBook} backs every hard-coded book integration (Immersive
 * Engineering, Integrated Dynamics, EvilCraft, MCA, Modonomicon), and each of those ids only exists
 * when its mod is present — so silently doing nothing for an absent item is the contract, not an
 * error case.
 */
class ModIntegrationsTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        GuideTomeAPI._installDelegate(AdapterRegistry.get());
    }

    private static final ResourceLocation REGISTERED =
            ResourceLocation.fromNamespaceAndPath("guidetome", "testprefix/book");
    private static final ResourceLocation ABSENT =
            ResourceLocation.fromNamespaceAndPath("guidetome", "testprefix/does_not_exist");

    /** The registry is a process-wide singleton; leave it as it was found. */
    @BeforeEach
    @AfterEach
    void clearOwnAdapters() {
        AdapterRegistry.get().unregisterAdapter(REGISTERED);
        AdapterRegistry.get().unregisterAdapter(ABSENT);
    }

    @Test
    void anAbsentItemRegistersNothing() {
        assertFalse(ModIntegrations.registerSimpleBook("minecraft", "does_not_exist", "testprefix"));
        assertTrue(AdapterRegistry.get().adapterFor(ABSENT).isEmpty());
    }

    @Test
    void aPresentItemRegistersAnIdentifyingAdapter() {
        assertTrue(ModIntegrations.registerSimpleBook("minecraft", "book", "testprefix"));

        Optional<GuideSystemAdapter> adapter = AdapterRegistry.get().adapterFor(REGISTERED);
        assertTrue(adapter.isPresent());
        assertEquals(ResourceLocation.fromNamespaceAndPath("minecraft", "book"),
                adapter.orElseThrow().identify(new ItemStack(Items.BOOK)).orElseThrow().bookId());
        assertTrue(adapter.orElseThrow().identify(new ItemStack(Items.PAPER)).isEmpty());
    }

}
