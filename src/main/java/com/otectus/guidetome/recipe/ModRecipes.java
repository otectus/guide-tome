package com.otectus.guidetome.recipe;

import com.otectus.guidetome.GuideTome;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Recipe serializer registration. Mirrors {@link com.otectus.guidetome.item.ModItems}: the register
 * is created here and hooked to the mod event bus from the mod constructor.
 *
 * <p>The serializer alone is not enough to make the recipe exist — a special recipe still needs a
 * JSON stub for the recipe manager to load. See {@code data/guidetome/recipe/tome_absorb.json}.
 */
public final class ModRecipes {

    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, GuideTome.MOD_ID);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<TomeAbsorbRecipe>> TOME_ABSORB =
            RECIPE_SERIALIZERS.register("tome_absorb",
                    () -> new SimpleCraftingRecipeSerializer<>(TomeAbsorbRecipe::new));

    private ModRecipes() {}

    public static void register(IEventBus bus) {
        RECIPE_SERIALIZERS.register(bus);
    }
}
