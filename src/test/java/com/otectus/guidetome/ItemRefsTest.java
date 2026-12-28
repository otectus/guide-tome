package com.otectus.guidetome;

import com.otectus.guidetome.impl.ItemRefs;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression tests for RT-02.
 *
 * <p>{@code ForgeRegistries.ITEMS} is a <em>defaulted</em> registry, so {@code getValue} on an
 * unregistered id returns {@code minecraft:air} instead of {@code null}. Nine {@code item == null}
 * guards across the mod were therefore dead code. {@link ItemRefs} restores the intended semantics;
 * {@link #forgeRegistryReturnsAirNotNullForUnknownIds()} pins the platform behaviour those guards
 * were written against so the regression cannot silently return.
 */
class ItemRefsTest {

    private static final ResourceLocation MISSING =
            ResourceLocation.fromNamespaceAndPath("nonexistentmod", "nonexistent_book");

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void itemRegistryReturnsAirNotNullForUnknownIds() {
        assertNotNull(BuiltInRegistries.ITEM.get(MISSING),
                "BuiltInRegistries.ITEM is defaulted; get() must never be null-checked");
        assertSame(Items.AIR, BuiltInRegistries.ITEM.get(MISSING));
        assertFalse(BuiltInRegistries.ITEM.containsKey(MISSING));
    }

    @Test
    void resolveReturnsNullForUnregisteredId() {
        assertNull(ItemRefs.resolve(MISSING));
        assertNull(ItemRefs.resolve(null));
        assertFalse(ItemRefs.exists(MISSING));
    }

    @Test
    void resolveReturnsTheItemForARegisteredId() {
        assertSame(Items.BOOK, ItemRefs.resolve(ResourceLocation.fromNamespaceAndPath("minecraft", "book")));
        assertTrue(ItemRefs.exists(ResourceLocation.fromNamespaceAndPath("minecraft", "book")));
    }

    @Test
    void airIsStillResolvableWhenExplicitlyRequested() {
        // minecraft:air *is* registered, so asking for it by name must still work — the fix must
        // not turn a legitimate air lookup into "unregistered".
        assertSame(Items.AIR, ItemRefs.resolve(ResourceLocation.fromNamespaceAndPath("minecraft", "air")));
        assertTrue(ItemRefs.exists(ResourceLocation.fromNamespaceAndPath("minecraft", "air")));
    }

    @Test
    void stackOfNeverProducesAnAirStackForAnUnknownId() {
        ItemStack stack = ItemRefs.stackOf(MISSING);
        assertTrue(stack.isEmpty());
        assertSame(ItemStack.EMPTY, stack);

        ItemStack real = ItemRefs.stackOf(ResourceLocation.fromNamespaceAndPath("minecraft", "book"));
        assertEquals(Items.BOOK, real.getItem());
        assertEquals(1, real.getCount());
    }

    @Test
    void openerForPrefersTheRetainedStackAndFailsClosedOtherwise() {
        ItemStack retained = new ItemStack(Items.WRITTEN_BOOK);
        TestFixtures.putCustomData(retained, tag -> tag.putString("example:book_id", "chapter_two"));

        assertSame(retained, ItemRefs.openerFor(MISSING, retained),
                "a surviving retained stack must be replayed even when the id is unknown");
        assertTrue(ItemRefs.openerFor(MISSING, ItemStack.EMPTY).isEmpty(),
                "no retained stack and no registered item must yield EMPTY so callers can fail closed");
        assertTrue(ItemRefs.openerFor(MISSING, null).isEmpty());
        assertEquals(Items.BOOK,
                ItemRefs.openerFor(ResourceLocation.fromNamespaceAndPath("minecraft", "book"), ItemStack.EMPTY).getItem());
    }
}
