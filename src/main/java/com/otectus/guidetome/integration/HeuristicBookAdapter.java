package com.otectus.guidetome.integration;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.GuideTomeConfig;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.impl.AbsorptionPolicy;
import com.otectus.guidetome.impl.FunctionalItemDetector;
import com.otectus.guidetome.impl.ItemRefs;
import com.otectus.guidetome.impl.UseSimulator;
import com.otectus.guidetome.item.ModDataComponents;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Generic catch-all: treats any item whose registry path contains a documentation keyword as a
 * guide book, unless it is excluded. Registered at priority {@code 0} so concrete adapters always
 * take precedence.
 *
 * <p>On 1.21.1, {@link #hasMeaningfulComponents} replaces the 1.20.1 NBT check: stacks carrying
 * non-cosmetic patched data components (or non-benign keys inside {@link DataComponents#CUSTOM_DATA})
 * are treated as stateful functional items unless claimed by an explicit adapter or
 * {@code #guidetome:guide_books}.
 */
public class HeuristicBookAdapter implements GuideSystemAdapter {

    /** Cosmetic/vanilla bookkeeping keys inside CUSTOM_DATA that do not indicate functional state. */
    private static final Set<String> BENIGN_CUSTOM_DATA_KEYS =
            Set.of("Damage", "RepairCost", "HideFlags", "display",
                    UseSimulator.VIRTUAL_TAG, AbsorptionPolicy.EXTRACTED_MARKER);

    /** Cosmetic/vanilla data components that do not distinguish a functional item. */
    private static final Set<DataComponentType<?>> BENIGN_COMPONENTS = Set.of(
            DataComponents.DAMAGE,
            DataComponents.REPAIR_COST,
            DataComponents.CUSTOM_NAME,
            DataComponents.ITEM_NAME,
            DataComponents.LORE,
            DataComponents.HIDE_ADDITIONAL_TOOLTIP,
            DataComponents.HIDE_TOOLTIP);

    private final ResourceLocation systemId;
    private final List<String> keywords;
    private final Set<ResourceLocation> blocklist;
    private final Set<String> blockedNamespaces;

    public HeuristicBookAdapter(ResourceLocation systemId, List<String> keywords,
                                Set<ResourceLocation> blocklist, Set<String> blockedNamespaces) {
        this.systemId = systemId;
        this.keywords = keywords;
        this.blocklist = blocklist;
        this.blockedNamespaces = blockedNamespaces;
    }

    @Override
    public ResourceLocation systemId() {
        return systemId;
    }

    @Override
    public int priority() {
        return 0;
    }

    @Override
    public Optional<BookKey> identify(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Optional.empty();
        if (UseSimulator.isVirtual(stack)) return Optional.empty();
        Item item = stack.getItem();
        if (item instanceof BlockItem) return Optional.empty();
        if (stack.is(ModTags.Items.ABSORB_BLOCKLIST)) {
            logSkip(stack, "absorb_blocklist tag");
            return Optional.empty();
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        if (id == null) return Optional.empty();
        if (GuideTome.MOD_ID.equals(id.getNamespace())) return Optional.empty();
        return classify(id, stack);
    }

    public Optional<BookKey> classify(ResourceLocation id, ItemStack stack) {
        if (blockedNamespaces.contains(id.getNamespace())) {
            logSkip(stack, "blocked namespace " + id.getNamespace());
            return Optional.empty();
        }
        if (blocklist.contains(id)) {
            logSkip(stack, "item blocklist");
            return Optional.empty();
        }
        if (looksFunctional(id, stack)) {
            logSkip(stack, "looksFunctional");
            return Optional.empty();
        }
        String path = id.getPath().toLowerCase(Locale.ROOT);
        for (String kw : keywords) {
            if (!kw.isEmpty() && path.contains(kw)) {
                if (verbose()) {
                    GuideTome.LOGGER.info("Heuristic matched {} on keyword '{}'", id, kw);
                }
                return Optional.of(new BookKey(systemId, id));
            }
        }
        return Optional.empty();
    }

    private boolean looksFunctional(ResourceLocation id, ItemStack stack) {
        if (FunctionalItemDetector.functionalPathMarker(id).isPresent()) return true;
        return stack.isDamageableItem() || stack.isEnchanted() || hasMeaningfulComponents(stack);
    }

    private static boolean hasMeaningfulComponents(ItemStack stack) {
        DataComponentPatch patch = stack.getComponentsPatch();
        if (patch.isEmpty()) return false;
        for (Map.Entry<DataComponentType<?>, Optional<?>> entry : patch.entrySet()) {
            DataComponentType<?> type = entry.getKey();
            if (BENIGN_COMPONENTS.contains(type)) continue;
            if (ModDataComponents.VIRTUAL.isBound() && type == ModDataComponents.VIRTUAL.get()) continue;
            if (ModDataComponents.EXTRACTED.isBound() && type == ModDataComponents.EXTRACTED.get()) continue;
            Optional<?> value = entry.getValue();
            if (value.isEmpty()) continue; // explicit removal of a default component
            if (type == DataComponents.CUSTOM_DATA && value.get() instanceof CustomData customData) {
                CompoundTag tag = customData.copyTag();
                for (String key : tag.getAllKeys()) {
                    if (!BENIGN_CUSTOM_DATA_KEYS.contains(key)) return true;
                }
                continue;
            }
            return true;
        }
        return false;
    }

    public Optional<String> matchedKeyword(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Optional.empty();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) return Optional.empty();
        String path = id.getPath().toLowerCase(Locale.ROOT);
        for (String kw : keywords) {
            if (!kw.isEmpty() && path.contains(kw)) return Optional.of(kw);
        }
        return Optional.empty();
    }

    private static void logSkip(ItemStack stack, String reason) {
        if (verbose()) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            GuideTome.LOGGER.info("Heuristic skipped {} ({})", id, reason);
        }
    }

    private static boolean verbose() {
        return GuideTomeConfig.COMMON_SPEC.isLoaded() && GuideTomeConfig.COMMON.verboseLogging.get();
    }

    @Override
    public void open(BookKey key, Player clientPlayer) {
        open(key, clientPlayer, ItemStack.EMPTY);
    }

    @Override
    public void open(BookKey key, Player clientPlayer, ItemStack sourceStack) {
        if (!clientPlayer.level().isClientSide) return;
        ItemStack opener = ItemRefs.openerFor(key.bookId(), sourceStack);
        if (opener.isEmpty()) {
            clientPlayer.displayClientMessage(
                    Component.translatable("guidetome.unknown_item", key.bookId().toString()), false);
            return;
        }
        UseSimulator.simulateClientUse(opener, clientPlayer);
    }

    @Override
    public void openServer(BookKey key, ServerPlayer serverPlayer, ItemStack sourceStack) {
        ItemStack opener = ItemRefs.openerFor(key.bookId(), sourceStack);
        if (opener.isEmpty()) return;
        UseSimulator.simulateServerUse(opener, serverPlayer);
    }

    @Override
    public Component displayName(BookKey key) {
        Item item = ItemRefs.resolve(key.bookId());
        return item == null ? Component.literal(key.bookId().toString()) : item.getDescription().copy();
    }

    @Override
    public ItemStack displayIcon(BookKey key) {
        return ItemRefs.stackOf(key.bookId());
    }
}
