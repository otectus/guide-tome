package com.otectus.guidetome.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideSystemAdapter;
import com.otectus.guidetome.api.GuideTomeAPI;
import com.otectus.guidetome.api.IGuideTomeData;
import com.otectus.guidetome.capability.GuideTomeCapabilities;
import com.otectus.guidetome.event.CapabilityEvents;
import com.otectus.guidetome.impl.AbsorptionPolicy;
import com.otectus.guidetome.impl.AbsorptionScan;
import com.otectus.guidetome.impl.ExcludedRecovery;
import com.otectus.guidetome.impl.FunctionalItemDetector;
import com.otectus.guidetome.impl.TomeGrant;
import com.otectus.guidetome.integration.HeuristicBookAdapter;
import com.otectus.guidetome.integration.ModTags;
import com.otectus.guidetome.integration.patchouli.PatchouliGuideAdapter;
import com.otectus.guidetome.network.GuideTomeNetwork;
import com.otectus.guidetome.network.UnlockBookPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The {@code /guidetome} command tree.
 */
@EventBusSubscriber(modid = GuideTome.MOD_ID)
public final class GuideTomeCommand {

    private static final int PURGE_PREVIEW_LIMIT = 30;
    private static final int PAGE_SIZE = 20;
    private static final int SCAN_LIST_LIMIT = 60;
    private static final String SCAN_REPORT_FILE = "guidetome-scan.txt";

    private GuideTomeCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher(), event.getBuildContext());
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext ctx) {
        dispatcher.register(Commands.literal("guidetome")
                .requires(s -> s.hasPermission(2))

                .then(Commands.literal("list")
                        .executes(c -> listBooks(c, self(c), 1))
                        .then(Commands.argument("page", IntegerArgumentType.integer(1))
                                .executes(c -> listBooks(c, self(c), page(c))))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(c -> listBooks(c, target(c), 1))
                                .then(Commands.argument("page", IntegerArgumentType.integer(1))
                                        .executes(c -> listBooks(c, target(c), page(c))))))

                .then(Commands.literal("give")
                        .executes(c -> giveTome(c, self(c)))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(c -> giveTome(c, target(c)))))

                .then(Commands.literal("unlock")
                        .then(Commands.argument("system", ResourceLocationArgument.id())
                                .then(Commands.argument("book", ResourceLocationArgument.id())
                                        .executes(c -> unlockBook(c, self(c)))
                                        .then(Commands.argument("target", EntityArgument.player())
                                                .executes(c -> unlockBook(c, target(c)))))))

                .then(Commands.literal("lock")
                        .then(Commands.argument("system", ResourceLocationArgument.id())
                                .then(Commands.argument("book", ResourceLocationArgument.id())
                                        .executes(c -> lockBook(c, self(c)))
                                        .then(Commands.argument("target", EntityArgument.player())
                                                .executes(c -> lockBook(c, target(c)))))))

                .then(Commands.literal("purge")
                        .executes(c -> purgeExcluded(c, self(c), false))
                        .then(Commands.literal("confirm")
                                .executes(c -> purgeExcluded(c, self(c), true))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(c -> purgeExcluded(c, target(c), true))))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(c -> purgeExcluded(c, target(c), false))))

                .then(Commands.literal("recover")
                        .executes(c -> recoverExcluded(c, self(c), false))
                        .then(Commands.literal("confirm")
                                .executes(c -> recoverExcluded(c, self(c), true))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(c -> recoverExcluded(c, target(c), true))))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(c -> recoverExcluded(c, target(c), false))))

                .then(Commands.literal("unmark")
                        .executes(c -> unmarkExtracted(c, self(c)))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(c -> unmarkExtracted(c, target(c)))))

                .then(Commands.literal("debug")
                        .then(Commands.literal("dump").executes(GuideTomeCommand::debugDump))
                        .then(Commands.literal("identify")
                                .executes(c -> debugIdentify(c, self(c)))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(c -> debugIdentify(c, target(c)))))
                        .then(Commands.literal("scan")
                                .executes(c -> debugScan(c, null))
                                .then(Commands.argument("namespace", StringArgumentType.word())
                                        .executes(c -> debugScan(c,
                                                StringArgumentType.getString(c, "namespace")))))));
    }

    private static ServerPlayer self(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return ctx.getSource().getPlayerOrException();
    }

    private static ServerPlayer target(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return EntityArgument.getPlayer(ctx, "target");
    }

    private static int page(CommandContext<CommandSourceStack> ctx) {
        return IntegerArgumentType.getInteger(ctx, "page");
    }

    private static IGuideTomeData dataOf(CommandSourceStack src, ServerPlayer player) {
        IGuideTomeData data = GuideTomeCapabilities.get(player).orElse(null);
        if (data == null) {
            src.sendFailure(Component.translatable("commands.guidetome.no_capability", name(player)));
        }
        return data;
    }

    private static String name(ServerPlayer player) {
        return player.getGameProfile().getName();
    }

    private static int listBooks(CommandContext<CommandSourceStack> ctx, ServerPlayer player, int page) {
        CommandSourceStack src = ctx.getSource();
        IGuideTomeData data = dataOf(src, player);
        if (data == null) return 0;

        List<BookKey> books = new ArrayList<>(data.getBooks());
        books.sort(Comparator.comparing(BookKey::toString));

        if (books.isEmpty()) {
            src.sendSuccess(() -> Component.translatable("commands.guidetome.list.empty", name(player)), false);
            return 0;
        }

        int pages = (books.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        if (page > pages) {
            final int requested = page;
            src.sendFailure(Component.translatable("commands.guidetome.list.bad_page", requested, pages));
            return 0;
        }

        final int shownPage = page;
        src.sendSuccess(() -> Component.translatable("commands.guidetome.list.header",
                name(player), books.size(), shownPage, pages).withStyle(ChatFormatting.GOLD), false);
        int from = (page - 1) * PAGE_SIZE;
        int to = Math.min(from + PAGE_SIZE, books.size());
        for (int i = from; i < to; i++) {
            BookKey key = books.get(i);
            boolean favorite = data.isFavorite(key);
            src.sendSuccess(() -> Component.translatable(
                    favorite ? "commands.guidetome.list.entry.favorite" : "commands.guidetome.list.entry",
                    key.toString()), false);
        }
        if (pages > 1) {
            src.sendSuccess(() -> Component.translatable("commands.guidetome.list.more",
                    name(player), Math.min(shownPage + 1, pages)).withStyle(ChatFormatting.GRAY), false);
        }
        return books.size();
    }

    private static int giveTome(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        TomeGrant.give(player);
        ctx.getSource().sendSuccess(
                () -> Component.translatable("commands.guidetome.give.success", name(player)), true);
        return 1;
    }

    private static int unlockBook(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        CommandSourceStack src = ctx.getSource();
        BookKey key = keyArg(ctx);
        IGuideTomeData data = dataOf(src, player);
        if (data == null) return 0;

        if (!data.unlockBook(key)) {
            src.sendFailure(Component.translatable("commands.guidetome.unlock.already",
                    key.toString(), name(player)));
            return 0;
        }
        GuideTomeNetwork.sendTo(player, new UnlockBookPacket(key, ItemStack.EMPTY));
        CapabilityEvents.syncTo(player);
        src.sendSuccess(() -> Component.translatable("commands.guidetome.unlock.success",
                key.toString(), name(player)), true);
        return 1;
    }

    private static int lockBook(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        CommandSourceStack src = ctx.getSource();
        BookKey key = keyArg(ctx);
        IGuideTomeData data = dataOf(src, player);
        if (data == null) return 0;

        if (!data.lockBook(key)) {
            src.sendFailure(Component.translatable("commands.guidetome.lock.absent",
                    key.toString(), name(player)));
            return 0;
        }
        CapabilityEvents.syncTo(player);
        src.sendSuccess(() -> Component.translatable("commands.guidetome.lock.success",
                key.toString(), name(player)), true);
        return 1;
    }

    private static BookKey keyArg(CommandContext<CommandSourceStack> ctx) {
        return new BookKey(ResourceLocationArgument.getId(ctx, "system"),
                ResourceLocationArgument.getId(ctx, "book"));
    }

    private static int purgeExcluded(CommandContext<CommandSourceStack> ctx, ServerPlayer player,
                                     boolean confirmed) {
        CommandSourceStack src = ctx.getSource();
        IGuideTomeData data = dataOf(src, player);
        if (data == null) return 0;

        var excluded = AbsorptionPolicy.findExcluded(data);
        if (excluded.isEmpty()) {
            src.sendSuccess(() -> Component.translatable("commands.guidetome.purge.none", name(player)), false);
            return 0;
        }
        if (!confirmed) {
            src.sendSuccess(() -> Component.translatable("commands.guidetome.purge.preview",
                    excluded.size(), name(player)).withStyle(ChatFormatting.GOLD), false);
            int shown = Math.min(excluded.size(), PURGE_PREVIEW_LIMIT);
            for (int i = 0; i < shown; i++) {
                var entry = excluded.get(i);
                src.sendSuccess(() -> Component.translatable("commands.guidetome.purge.entry",
                        entry.key().toString(), entry.reason().name()), false);
            }
            if (excluded.size() > shown) {
                int hidden = excluded.size() - shown;
                src.sendSuccess(() -> Component.translatable("commands.guidetome.purge.truncated", hidden), false);
            }
            src.sendSuccess(() -> Component.translatable("commands.guidetome.purge.confirm_hint")
                    .withStyle(ChatFormatting.YELLOW), false);
            src.sendSuccess(() -> Component.translatable("commands.guidetome.purge.shared_item_warning")
                    .withStyle(ChatFormatting.GRAY), false);
            return excluded.size();
        }
        List<AbsorptionPolicy.ExcludedEntry> destroyable = new ArrayList<>();
        int recoverable = 0;
        for (AbsorptionPolicy.ExcludedEntry entry : excluded) {
            if (AbsorptionPolicy.isRecoverable(data, entry)) {
                recoverable++;
            } else {
                destroyable.add(entry);
            }
        }
        int removed = AbsorptionPolicy.purge(data, destroyable);
        CapabilityEvents.syncTo(player);
        src.sendSuccess(() -> Component.translatable("commands.guidetome.purge.done",
                removed, name(player)), true);
        if (recoverable > 0) {
            final int skipped = recoverable;
            src.sendSuccess(() -> Component.translatable("commands.guidetome.purge.recoverable_hint",
                    skipped).withStyle(ChatFormatting.YELLOW), false);
        }
        GuideTome.LOGGER.info("Guide Tome: purged {} excluded entries for {}", removed, name(player));
        return removed;
    }

    private static int recoverExcluded(CommandContext<CommandSourceStack> ctx, ServerPlayer player,
                                       boolean confirmed) {
        CommandSourceStack src = ctx.getSource();
        IGuideTomeData data = dataOf(src, player);
        if (data == null) return 0;

        var excluded = AbsorptionPolicy.findExcluded(data);
        if (excluded.isEmpty()) {
            src.sendSuccess(() -> Component.translatable("commands.guidetome.recover.none", name(player)), false);
            return 0;
        }
        if (!confirmed) {
            src.sendSuccess(() -> Component.translatable("commands.guidetome.recover.preview",
                    excluded.size(), name(player)).withStyle(ChatFormatting.GOLD), false);
            int shown = Math.min(excluded.size(), PURGE_PREVIEW_LIMIT);
            for (int i = 0; i < shown; i++) {
                var entry = excluded.get(i);
                src.sendSuccess(() -> Component.translatable("commands.guidetome.recover.entry",
                        entry.key().toString(), entry.reason().name()), false);
            }
            if (excluded.size() > shown) {
                int hidden = excluded.size() - shown;
                src.sendSuccess(() -> Component.translatable("commands.guidetome.recover.truncated",
                        hidden), false);
            }
            src.sendSuccess(() -> Component.translatable("commands.guidetome.recover.confirm_hint")
                    .withStyle(ChatFormatting.YELLOW), false);
            return excluded.size();
        }
        ExcludedRecovery.Result result = ExcludedRecovery.recover(player, data, excluded);
        CapabilityEvents.syncTo(player);
        src.sendSuccess(() -> Component.translatable("commands.guidetome.recover.done",
                result.recovered(), name(player)), true);
        if (result.deliveryFailed() > 0) {
            src.sendSuccess(() -> Component.translatable("commands.guidetome.recover.delivery_failed",
                    result.deliveryFailed()).withStyle(ChatFormatting.RED), false);
        }
        if (result.noRetainedStack() > 0) {
            src.sendSuccess(() -> Component.translatable("commands.guidetome.recover.no_stack",
                    result.noRetainedStack()).withStyle(ChatFormatting.GRAY), false);
        }
        GuideTome.LOGGER.info("Guide Tome: recovered {} excluded entries for {}",
                result.recovered(), name(player));
        return result.recovered();
    }

    private static int unmarkExtracted(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        CommandSourceStack src = ctx.getSource();
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) {
            src.sendFailure(Component.translatable("commands.guidetome.unmark.empty_hand", name(player)));
            return 0;
        }
        if (!AbsorptionPolicy.clearExtracted(held)) {
            src.sendFailure(Component.translatable("commands.guidetome.unmark.not_marked",
                    held.getHoverName()));
            return 0;
        }
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        src.sendSuccess(() -> Component.translatable("commands.guidetome.unmark.success",
                held.getHoverName(), name(player)), true);
        return 1;
    }

    private static int debugDump(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        var adapters = GuideTomeAPI.allAdapters();
        src.sendSuccess(() -> Component.translatable("commands.guidetome.dump.header", adapters.size())
                .withStyle(ChatFormatting.GOLD), false);
        for (GuideSystemAdapter a : adapters) {
            int bulk = a.supportsBulkEnumeration() ? a.enumerateAll().size() : -1;
            src.sendSuccess(() -> Component.translatable("commands.guidetome.dump.entry",
                    a.systemId().toString(), a.priority(), bulk), false);
        }
        return 1;
    }

    private static int debugScan(CommandContext<CommandSourceStack> ctx, String namespace) {
        CommandSourceStack src = ctx.getSource();
        src.sendSuccess(() -> Component.translatable("commands.guidetome.scan.working")
                .withStyle(ChatFormatting.GRAY), false);

        AbsorptionScan.Report report;
        try {
            report = AbsorptionScan.run();
        } catch (Throwable t) {
            GuideTome.LOGGER.error("Guide Tome: absorption scan failed", t);
            src.sendFailure(Component.translatable("commands.guidetome.scan.failed", String.valueOf(t)));
            return 0;
        }

        if (namespace != null) {
            List<AbsorptionScan.Absorbed> items = report.inNamespace(namespace);
            if (items.isEmpty()) {
                src.sendSuccess(() -> Component.translatable("commands.guidetome.scan.namespace_empty",
                        namespace), false);
                return 0;
            }
            src.sendSuccess(() -> Component.translatable("commands.guidetome.scan.namespace_header",
                    items.size(), namespace).withStyle(ChatFormatting.GOLD), false);
            int shown = Math.min(items.size(), SCAN_LIST_LIMIT);
            for (int i = 0; i < shown; i++) {
                AbsorptionScan.Absorbed a = items.get(i);
                src.sendSuccess(() -> Component.translatable("commands.guidetome.scan.entry",
                        a.itemId().toString(), a.systemId().toString()), false);
            }
            if (items.size() > shown) {
                int hidden = items.size() - shown;
                src.sendSuccess(() -> Component.translatable("commands.guidetome.scan.truncated", hidden), false);
            }
            return items.size();
        }

        src.sendSuccess(() -> Component.translatable("commands.guidetome.scan.summary",
                report.scanned(), report.absorbedCount(), report.excluded().size())
                .withStyle(ChatFormatting.GOLD), false);
        report.byAdapter().forEach((id, count) ->
                src.sendSuccess(() -> Component.translatable("commands.guidetome.scan.by_adapter",
                        count, id.toString()), false));

        writeReport(src, report);
        src.sendSuccess(() -> Component.translatable("commands.guidetome.scan.drilldown_hint")
                .withStyle(ChatFormatting.GRAY), false);
        return report.absorbedCount();
    }

    private static void writeReport(CommandSourceStack src, AbsorptionScan.Report report) {
        if (src.getServer() == null) return;
        Path target = src.getServer().getServerDirectory().resolve(SCAN_REPORT_FILE);
        try {
            AbsorptionScan.write(report, target);
            src.sendSuccess(() -> Component.translatable("commands.guidetome.scan.written",
                    target.toString()).withStyle(ChatFormatting.GREEN), false);
        } catch (Exception e) {
            GuideTome.LOGGER.warn("Guide Tome: could not write the scan report to {}", target, e);
            src.sendFailure(Component.translatable("commands.guidetome.scan.write_failed",
                    target.toString()));
        }
    }

    private static void describePatchouli(CommandSourceStack src, PatchouliGuideAdapter adapter,
                                          ItemStack held) {
        var key = adapter.identify(held);
        if (key.isEmpty()) return;
        ResourceLocation heldId = BuiltInRegistries.ITEM.getKey(held.getItem());
        boolean generic = PatchouliGuideAdapter.GUIDE_BOOK_ITEM.equals(heldId);
        src.sendSuccess(() -> Component.translatable("commands.guidetome.identify.patchouli.form",
                generic ? "generic" : "custom"), false);
        PatchouliGuideAdapter.OpenPlan plan = adapter.describeOpen(key.get(), held);
        src.sendSuccess(() -> Component.translatable("commands.guidetome.identify.patchouli.strategy",
                plan.strategy().name()), false);
        ResourceLocation openerId = plan.opener().isEmpty()
                ? null
                : BuiltInRegistries.ITEM.getKey(plan.opener().getItem());
        src.sendSuccess(() -> Component.translatable("commands.guidetome.identify.patchouli.opener",
                openerId == null ? "-" : openerId.toString()), false);
    }

    private static int debugIdentify(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        CommandSourceStack src = ctx.getSource();
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) {
            src.sendFailure(Component.translatable("commands.guidetome.identify.empty_hand", name(player)));
            return 0;
        }
        ResourceLocation heldId = BuiltInRegistries.ITEM.getKey(held.getItem());
        src.sendSuccess(() -> Component.translatable("commands.guidetome.identify.item",
                String.valueOf(heldId)).withStyle(ChatFormatting.GOLD), false);

        DataComponentPatch patch = held.getComponentsPatch();
        String componentSummary = patch.isEmpty()
                ? "none"
                : patch.size() + " component(s): " + patch.entrySet().stream()
                        .map(e -> {
                            ResourceLocation id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(e.getKey());
                            String label = id == null ? String.valueOf(e.getKey()) : id.toString();
                            return e.getValue().isPresent() ? label : "!" + label;
                        })
                        .sorted()
                        .collect(Collectors.joining(","));
        src.sendSuccess(() -> Component.translatable("commands.guidetome.identify.nbt", componentSummary), false);
        src.sendSuccess(() -> Component.translatable("commands.guidetome.identify.marker",
                String.valueOf(AbsorptionPolicy.isExtracted(held))), false);
        src.sendSuccess(() -> Component.translatable("commands.guidetome.identify.blocklist_tag",
                String.valueOf(held.is(ModTags.Items.ABSORB_BLOCKLIST))), false);
        src.sendSuccess(() -> Component.translatable("commands.guidetome.identify.guide_books_tag",
                String.valueOf(held.is(ModTags.Items.GUIDE_BOOKS))), false);

        AbsorptionPolicy.Decision policy = AbsorptionPolicy.evaluate(held);
        src.sendSuccess(() -> Component.translatable("commands.guidetome.identify.policy",
                policy.excluded() ? "EXCLUDED (" + policy.reason() + ")" : "ALLOWED"), false);
        FunctionalItemDetector.Decision functional = FunctionalItemDetector.evaluate(held);
        src.sendSuccess(() -> Component.translatable("commands.guidetome.identify.functional",
                String.valueOf(functional.functional()), functional.reason().name(),
                functional.detail() == null || functional.detail().isEmpty() ? "-" : functional.detail()),
                false);

        GuideSystemAdapter match = null;
        for (GuideSystemAdapter a : GuideTomeAPI.allAdapters()) {
            if (a.identify(held).isPresent()) {
                match = a;
                break;
            }
        }
        if (match == null) {
            src.sendSuccess(() -> Component.translatable("commands.guidetome.identify.no_adapter"), false);
            src.sendSuccess(() -> policy.excluded()
                    ? Component.translatable("commands.guidetome.identify.verdict.excluded",
                            policy.reason().name()).withStyle(ChatFormatting.RED)
                    : Component.translatable("commands.guidetome.identify.verdict.no_match")
                            .withStyle(ChatFormatting.RED), false);
            return 1;
        }
        final GuideSystemAdapter matched = match;
        src.sendSuccess(() -> Component.translatable("commands.guidetome.identify.claimed_by",
                matched.systemId().toString()), false);
        src.sendSuccess(() -> Component.translatable("commands.guidetome.identify.priority",
                matched.priority()), false);
        FunctionalItemDetector.functionalPathMarker(heldId).ifPresent(marker ->
                src.sendSuccess(() -> Component.translatable(
                        "commands.guidetome.identify.path_marker", marker)
                        .withStyle(ChatFormatting.GRAY), false));
        if (matched instanceof PatchouliGuideAdapter patchouli) {
            describePatchouli(src, patchouli, held);
        }
        if (matched instanceof HeuristicBookAdapter heuristic) {
            heuristic.matchedKeyword(held).ifPresent(kw ->
                    src.sendSuccess(() -> Component.translatable(
                            "commands.guidetome.identify.keyword", kw), false));
        }
        if (policy.excluded()) {
            src.sendSuccess(() -> Component.translatable("commands.guidetome.identify.verdict.excluded",
                    policy.reason().name()).withStyle(ChatFormatting.RED), false);
            src.sendSuccess(() -> Component.translatable("commands.guidetome.identify.overridden",
                    matched.systemId().toString()).withStyle(ChatFormatting.GRAY), false);
        } else {
            src.sendSuccess(() -> Component.translatable("commands.guidetome.identify.verdict.absorb",
                    matched.systemId().toString()).withStyle(ChatFormatting.GREEN), false);
        }
        return 1;
    }
}
