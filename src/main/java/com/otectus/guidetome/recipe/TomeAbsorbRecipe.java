package com.otectus.guidetome.recipe;

import com.otectus.guidetome.api.UnlockResult;
import com.otectus.guidetome.impl.ExplicitReabsorption;
import com.otectus.guidetome.impl.TomeCraftingMatcher;
import com.otectus.guidetome.item.ModItems;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ForgeHooks;

import java.util.Optional;
import java.util.UUID;

/**
 * Guide Tome plus one or more books in any crafting grid yields the Guide Tome, with the books
 * filed into the crafting player's library.
 *
 * <p>This has to be a {@link CustomRecipe} rather than a JSON shapeless recipe because "is this a
 * book" is decided at runtime by the adapter chain, which depends on config, item tags, datapacks
 * and which mods are installed. No fixed {@code Ingredient} can express it.
 *
 * <p>{@link #assemble} remains a pure preview. The library write happens in
 * {@link #getRemainingItems}, which Forge calls with the crafting player set while the grid still
 * contains its ingredients. This is also the point where vanilla asks what each slot should retain,
 * so a duplicate or failed store can stay in that same slot without an inventory refund or drop.
 *
 * <p>The input tome is consumed by that shrink and replaced by the output. Because
 * {@link com.otectus.guidetome.item.GuideTomeItem} is stateless — no NBT, all data in a player
 * capability — tome-in/tome-out is a clean no-op. The tome slot never has a remainder because the
 * recipe output already replaces it.
 */
public class TomeAbsorbRecipe extends CustomRecipe {

    private record PendingTake(UUID playerId, int serverTick) {}

    /**
     * Tracks an in-flight {@code ResultSlot#onTake} for a {@link com.otectus.guidetome.item.GuideTomeItem}
     * output on the server thread. If a config/datapack reload narrows {@link com.otectus.guidetome.impl.AbsorptionPolicy}
     * between preview and take, vanilla's {@code RecipeManager#getRemainingItemsFor} fallback would
     * otherwise return the live input stacks (duplicating both the Guide Tome and stacked books).
     * Matching the in-flight take routes into {@link #getRemainingItems}, which consumes the input
     * tome and preserves exactly one copy per unstored book ingredient.
     */
    private static final ThreadLocal<PendingTake> PENDING_TAKE = new ThreadLocal<>();

    public TomeAbsorbRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    /** Called synchronously from {@code ItemCraftedEvent} immediately before {@code getRemainingItemsFor}. */
    public static void noteTomeCraftTake(ServerPlayer player) {
        if (player == null || player.server == null) return;
        PENDING_TAKE.set(new PendingTake(player.getUUID(), player.server.getTickCount()));
    }

    private static boolean isInFlightTomeTake(CraftingContainer container) {
        if (!(ForgeHooks.getCraftingPlayer() instanceof ServerPlayer player) || player.server == null) {
            return false;
        }
        PendingTake pending = PENDING_TAKE.get();
        return pending != null
                && pending.playerId().equals(player.getUUID())
                && pending.serverTick() == player.server.getTickCount()
                && TomeCraftingMatcher.hasAbsorbShape(container);
    }

    @Override
    public boolean matches(CraftingContainer container, Level level) {
        // The logical client answers on shape alone. It has no authority -- the grid preview is
        // computed server-side and pushed -- but it does consult its own RecipeManager inside the
        // predicted ResultSlot.onTake, where a disagreement would corrupt the displayed stacks.
        // See TomeCraftingMatcher.hasAbsorbShape for the full reasoning.
        if (level != null && level.isClientSide) {
            return TomeCraftingMatcher.hasAbsorbShape(container);
        }
        if (TomeCraftingMatcher.scan(container).isPresent()) {
            return true;
        }
        return isInFlightTomeTake(container);
    }

    @Override
    public ItemStack assemble(CraftingContainer container, RegistryAccess registryAccess) {
        // Reads the tome slot directly rather than re-running the scan, so it agrees with whichever
        // branch of matches() accepted this grid. Hands back the player's own tome so a custom name
        // or another mod's NBT survives the craft.
        int tomeSlot = TomeCraftingMatcher.tomeSlot(container);
        if (tomeSlot < 0) return ItemStack.EMPTY;
        ItemStack output = container.getItem(tomeSlot).copy();
        output.setCount(1);
        return output;
    }

    /**
     * Commits each explicit book filing and lets vanilla preserve an unconsumed ingredient in its
     * original slot. Client prediction and non-player crafting never write player data; they return
     * one copy of every non-tome ingredient until the authoritative server result synchronizes.
     */
    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingContainer container) {
        PENDING_TAKE.remove();
        NonNullList<ItemStack> remaining =
                NonNullList.withSize(container.getContainerSize(), ItemStack.EMPTY);
        int tomeSlot = TomeCraftingMatcher.tomeSlot(container);
        if (tomeSlot < 0) return remaining;

        if (!(ForgeHooks.getCraftingPlayer() instanceof ServerPlayer player)) {
            preserveBookIngredients(container, tomeSlot, remaining);
            return remaining;
        }

        Optional<TomeCraftingMatcher.Match> maybe = TomeCraftingMatcher.scan(container);
        if (maybe.isEmpty()) {
            // Fail closed if config or policy changed between preview and take: never delete an
            // ingredient that was not positively identified and stored by this invocation.
            preserveBookIngredients(container, tomeSlot, remaining);
            return remaining;
        }

        for (TomeCraftingMatcher.Entry entry : maybe.get().books()) {
            UnlockResult result = ExplicitReabsorption.store(player, entry.key(), entry.stack());
            if (result != UnlockResult.ADDED) {
                remaining.set(entry.slot(), entry.stack().copyWithCount(1));
            }
        }
        return remaining;
    }

    private static void preserveBookIngredients(CraftingContainer container, int tomeSlot,
                                                NonNullList<ItemStack> remaining) {
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            if (slot == tomeSlot || container.getItem(slot).isEmpty()) continue;
            remaining.set(slot, container.getItem(slot).copyWithCount(1));
        }
    }

    /** Works in the 2x2 player grid as well as the 3x3 table. */
    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    /**
     * Vanilla special recipes return {@link ItemStack#EMPTY} here; naming the real output is more
     * informative for anything that inspects recipes, and is safe because {@code isSpecial()} keeps
     * this recipe out of the recipe book and out of recipe unlocking.
     */
    @Override
    public ItemStack getResultItem(RegistryAccess registryAccess) {
        return new ItemStack(ModItems.GUIDE_TOME.get());
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.TOME_ABSORB.get();
    }
}
