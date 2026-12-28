package com.otectus.guidetome;

import com.otectus.guidetome.recipe.TomeAbsorbRecipe;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the recipe class itself: the grid sizes it accepts, that it stays out of the recipe book,
 * and that it is inert without a tome.
 */
class TomeAbsorbRecipeTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static TomeAbsorbRecipe recipe() {
        return new TomeAbsorbRecipe(CraftingBookCategory.MISC);
    }

    private static CraftingInput input3x3(ItemStack... items) {
        List<ItemStack> slots = new ArrayList<>(9);
        for (int i = 0; i < 9; i++) {
            slots.add(i < items.length ? items[i] : ItemStack.EMPTY);
        }
        return CraftingInput.of(3, 3, slots);
    }

    @Test
    void worksInTheTwoByTwoInventoryGrid() {
        assertTrue(recipe().canCraftInDimensions(2, 2));
        assertTrue(recipe().canCraftInDimensions(3, 3));
        assertTrue(recipe().canCraftInDimensions(1, 2), "a tome plus one book needs only two slots");
    }

    @Test
    void doesNotFitInASingleSlot() {
        assertFalse(recipe().canCraftInDimensions(1, 1));
    }

    @Test
    void isSpecialSoItStaysOutOfTheRecipeBook() {
        assertTrue(recipe().isSpecial());
    }

    @Test
    void aGridWithoutATomeNeitherMatchesNorAssembles() {
        CraftingInput grid = input3x3(new ItemStack(Items.PAPER));
        assertFalse(recipe().matches(grid, null));
        assertTrue(recipe().assemble(grid, TestFixtures.registries()).isEmpty());
    }

    @Test
    void matchingDoesNotConsumeTheGrid() {
        ItemStack books = new ItemStack(Items.PAPER, 4);
        CraftingInput grid = input3x3(books);
        recipe().matches(grid, null);
        recipe().assemble(grid, TestFixtures.registries());
        assertEquals(4, books.getCount(), "preview evaluation must never consume an ingredient");
    }
}
