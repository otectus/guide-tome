package com.otectus.guidetome.impl;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideTomeAPI;
import com.otectus.guidetome.integration.HeuristicBookAdapter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Answers the question a packmaker actually has: <em>given this configuration, which items in this
 * pack would the Guide Tome absorb?</em>
 *
 * <p>Every other diagnostic in the mod is reactive — {@code debug identify} explains one item you
 * are already holding, and the purge command cleans up after a functional book was absorbed by
 * mistake. Both require someone to have already lost an item. This sweeps the whole item registry
 * before that happens, so a pack can be audited up front.
 *
 * <p>Classification deliberately reuses the real absorption path rather than reimplementing it:
 * {@link AbsorptionPolicy#evaluate} for the global gate, then {@link GuideTomeAPI#identify} for the
 * adapter loop. A report that disagreed with what absorption actually does would be worse than no
 * report at all.
 */
public final class AbsorptionScan {

    private AbsorptionScan() {}

    /** One item the current configuration would absorb, and the adapter that would claim it. */
    public record Absorbed(ResourceLocation itemId, ResourceLocation systemId) {}

    /** One item the global safety gate would refuse, and why. */
    public record Excluded(ResourceLocation itemId, AbsorptionPolicy.Reason reason) {}

    /**
     * One item the functional-item detector refused. Reported apart from the hard exclusions
     * because it is the one refusal a packmaker cannot override with a tag or a config entry.
     */
    public record FunctionalExcluded(ResourceLocation itemId,
                                     AbsorptionPolicy.Reason policyReason,
                                     FunctionalItemDetector.Reason detectorReason) {}

    /**
     * One item whose name matched a documentation keyword but which no adapter ended up claiming.
     * This is where a mis-named guide and a well-named piece of gear both surface.
     */
    public record HeuristicRejected(ResourceLocation itemId, String keyword) {}

    /**
     * @param scanned           every item considered.
     * @param absorbed          items that would be absorbed, sorted by item id.
     * @param excluded          items an adapter claimed but a hard exclusion refused, sorted by item id.
     * @param byAdapter         absorbed counts per adapter systemId, descending.
     * @param byNamespace       absorbed counts per item namespace, descending.
     * @param functional        items an adapter claimed but functional-item safety refused.
     * @param heuristicRejected items whose name matched a keyword but which no adapter claimed.
     * @param unrecognized      items no adapter claimed and no keyword matched.
     */
    public record Report(int scanned,
                         List<Absorbed> absorbed,
                         List<Excluded> excluded,
                         Map<ResourceLocation, Integer> byAdapter,
                         Map<String, Integer> byNamespace,
                         List<FunctionalExcluded> functional,
                         List<HeuristicRejected> heuristicRejected,
                         int unrecognized) {

        /**
         * The pre-1.0.1 shape, kept so existing callers and tests that hand-build a report compile
         * unchanged. The new sections read as empty rather than absent.
         */
        public Report(int scanned,
                      List<Absorbed> absorbed,
                      List<Excluded> excluded,
                      Map<ResourceLocation, Integer> byAdapter,
                      Map<String, Integer> byNamespace) {
            this(scanned, absorbed, excluded, byAdapter, byNamespace, List.of(), List.of(), 0);
        }

        public int absorbedCount() {
            return absorbed.size();
        }

        /** Absorbed entries in one namespace, for a drill-down that does not re-run the scan. */
        public List<Absorbed> inNamespace(String namespace) {
            return absorbed.stream()
                    .filter(a -> a.itemId().getNamespace().equals(namespace))
                    .toList();
        }
    }

    /**
     * Classifies every registered item.
     *
     * <p>This is O(items x adapters) and allocates one stack per item — measured in tens of
     * thousands of iterations on a large pack. It is a deliberate, operator-invoked cost, never run
     * on a tick.
     */
    public static Report run() {
        List<Absorbed> absorbed = new ArrayList<>();
        List<Excluded> excluded = new ArrayList<>();
        List<FunctionalExcluded> functional = new ArrayList<>();
        List<HeuristicRejected> heuristicRejected = new ArrayList<>();
        Map<ResourceLocation, Integer> byAdapter = new LinkedHashMap<>();
        Map<String, Integer> byNamespace = new LinkedHashMap<>();
        HeuristicBookAdapter heuristic = registeredHeuristic();
        int unrecognized = 0;
        int scanned = 0;

        for (Map.Entry<net.minecraft.resources.ResourceKey<Item>, Item> entry
                : ForgeRegistries.ITEMS.getEntries()) {
            ResourceLocation itemId = entry.getKey().location();
            Item item = entry.getValue();
            if (item == null) continue;

            ItemStack stack;
            try {
                // getDefaultInstance(), not new ItemStack(item): items that ship default NBT are
                // classified as they would actually be encountered, since NBT feeds the heuristic.
                stack = item.getDefaultInstance();
            } catch (Throwable t) {
                GuideTome.LOGGER.warn("Guide Tome scan: {} threw building its default stack; skipped",
                        itemId, t);
                continue;
            }
            if (stack == null || stack.isEmpty()) continue;
            scanned++;

            AbsorptionPolicy.Decision decision;
            try {
                decision = AbsorptionPolicy.evaluate(stack);
            } catch (Throwable t) {
                GuideTome.LOGGER.warn("Guide Tome scan: policy threw for {}; skipped", itemId, t);
                continue;
            }

            Optional<BookKey> claim = claimFor(stack, itemId);
            if (claim.isEmpty()) {
                // Nothing claimed it. Whether its name looked like documentation is the difference
                // between "this pack has a mis-named guide" and "there is nothing here", so the two
                // are counted apart rather than both vanishing from the report.
                Optional<String> keyword = heuristic == null
                        ? Optional.empty()
                        : matchedKeyword(heuristic, stack, itemId);
                if (keyword.isPresent()) {
                    heuristicRejected.add(new HeuristicRejected(itemId, keyword.get()));
                } else {
                    unrecognized++;
                }
                continue;
            }

            if (decision.excluded() && decision.reason() == AbsorptionPolicy.Reason.FUNCTIONAL_ITEM) {
                // Reported apart from the hard exclusions: this refusal is structural and cannot be
                // undone from a config file, so an operator reading the report must not go looking
                // for the exclusion entry that caused it.
                functional.add(new FunctionalExcluded(itemId, decision.reason(),
                        FunctionalItemDetector.evaluate(stack).reason()));
            } else if (decision.excluded()) {
                // An adapter wanted it but the safety gate wins. Worth reporting: this is the set a
                // packmaker's exclusion entries are actively protecting, and the set that would be
                // absorbed if one of those entries were removed.
                excluded.add(new Excluded(itemId, decision.reason()));
            } else {
                absorbed.add(new Absorbed(itemId, claim.get().systemId()));
                byAdapter.merge(claim.get().systemId(), 1, Integer::sum);
                byNamespace.merge(itemId.getNamespace(), 1, Integer::sum);
            }
        }

        absorbed.sort(Comparator.comparing(a -> a.itemId().toString()));
        excluded.sort(Comparator.comparing(e -> e.itemId().toString()));
        functional.sort(Comparator.comparing(f -> f.itemId().toString()));
        heuristicRejected.sort(Comparator.comparing(h -> h.itemId().toString()));
        return new Report(scanned, List.copyOf(absorbed), List.copyOf(excluded),
                sortedByCountDescending(byAdapter, ResourceLocation::toString),
                sortedByCountDescending(byNamespace, s -> s),
                List.copyOf(functional), List.copyOf(heuristicRejected), unrecognized);
    }

    /**
     * The registered keyword adapter, if the pack has one. Looked up once per scan rather than per
     * item, and tolerant of its absence: a pack that disabled the heuristic still gets a report.
     */
    private static HeuristicBookAdapter registeredHeuristic() {
        for (var adapter : GuideTomeAPI.allAdapters()) {
            if (adapter instanceof HeuristicBookAdapter h) return h;
        }
        return null;
    }

    /** Same exception isolation as {@link #claimFor}: a broken keyword check loses one line, not the scan. */
    private static Optional<String> matchedKeyword(HeuristicBookAdapter heuristic, ItemStack stack,
                                                   ResourceLocation itemId) {
        try {
            Optional<String> keyword = heuristic.matchedKeyword(stack);
            return keyword == null ? Optional.empty() : keyword;
        } catch (Throwable t) {
            GuideTome.LOGGER.warn("Guide Tome scan: keyword check threw for {}; skipped", itemId, t);
            return Optional.empty();
        }
    }

    /**
     * Which adapter would claim {@code stack}, ignoring the global gate.
     *
     * <p>{@link GuideTomeAPI#identify} applies the gate itself and returns empty for an excluded
     * item, which would make "excluded" and "no adapter wanted it" indistinguishable — and those
     * mean very different things to a packmaker. The adapter loop is therefore run directly, with
     * the same per-adapter exception isolation the registry uses, so one broken third-party adapter
     * cannot abort the scan.
     */
    private static Optional<BookKey> claimFor(ItemStack stack, ResourceLocation itemId) {
        for (var adapter : GuideTomeAPI.allAdapters()) {
            try {
                Optional<BookKey> result = adapter.identify(stack);
                if (result != null && result.isPresent()) return result;
            } catch (Throwable t) {
                GuideTome.LOGGER.warn("Guide Tome scan: adapter {} threw for {}; skipped",
                        safeId(adapter), itemId, t);
            }
        }
        return Optional.empty();
    }

    private static Object safeId(com.otectus.guidetome.api.GuideSystemAdapter adapter) {
        try {
            return adapter.systemId();
        } catch (Throwable t) {
            return adapter.getClass().getName();
        }
    }

    private static <K> Map<K, Integer> sortedByCountDescending(Map<K, Integer> counts,
                                                               java.util.function.Function<K, String> keyName) {
        List<Map.Entry<K, Integer>> entries = new ArrayList<>(counts.entrySet());
        entries.sort(Map.Entry.<K, Integer>comparingByValue().reversed()
                .thenComparing(e -> keyName.apply(e.getKey())));
        Map<K, Integer> sorted = new LinkedHashMap<>();
        for (Map.Entry<K, Integer> e : entries) {
            sorted.put(e.getKey(), e.getValue());
        }
        return sorted;
    }

    /**
     * Renders the full report as plain text. The in-game summary is necessarily bounded by the chat
     * buffer; a pack with 400 absorbable items needs the whole list somewhere reviewable.
     */
    public static String render(Report report) {
        StringBuilder sb = new StringBuilder();
        sb.append("Guide Tome — absorption scan\n");
        sb.append("=================================\n");
        sb.append("Items scanned:  ").append(report.scanned()).append('\n');
        sb.append("Would absorb:   ").append(report.absorbedCount()).append('\n');
        sb.append("Gate-protected: ").append(report.excluded().size())
                .append("  (an adapter claimed these; a global exclusion refused them)\n\n");

        sb.append("By adapter\n----------\n");
        if (report.byAdapter().isEmpty()) {
            sb.append("  (none)\n");
        } else {
            report.byAdapter().forEach((id, count) ->
                    sb.append("  ").append(count).append("\t").append(id).append('\n'));
        }

        sb.append("\nBy namespace\n------------\n");
        if (report.byNamespace().isEmpty()) {
            sb.append("  (none)\n");
        } else {
            report.byNamespace().forEach((ns, count) ->
                    sb.append("  ").append(count).append("\t").append(ns).append('\n'));
        }

        sb.append("\nWould be absorbed\n-----------------\n");
        if (report.absorbed().isEmpty()) {
            sb.append("  (none)\n");
        } else {
            // Grouped by namespace so a packmaker can review one mod at a time.
            Map<String, List<Absorbed>> grouped = new TreeMap<>();
            for (Absorbed a : report.absorbed()) {
                grouped.computeIfAbsent(a.itemId().getNamespace(), k -> new ArrayList<>()).add(a);
            }
            grouped.forEach((ns, items) -> {
                sb.append("\n  [").append(ns).append("]  ").append(items.size()).append(" item(s)\n");
                for (Absorbed a : items) {
                    sb.append("    ").append(a.itemId()).append("\t<- ").append(a.systemId()).append('\n');
                }
            });
        }

        sb.append("\nProtected by a hard exclusion\n-----------------------------\n");
        if (report.excluded().isEmpty()) {
            sb.append("  (none)\n");
        } else {
            for (Excluded e : report.excluded()) {
                sb.append("  ").append(e.itemId()).append("\t(").append(e.reason()).append(")\n");
            }
        }

        sb.append("\nProtected by functional-item safety\n----------------------------------\n");
        if (report.functional().isEmpty()) {
            sb.append("  (none)\n");
        } else {
            for (FunctionalExcluded f : report.functional()) {
                sb.append("  ").append(f.itemId()).append("\t(").append(f.detectorReason()).append(")\n");
            }
        }

        sb.append("\nHeuristic rejected (keyword matched, functional marker vetoed)\n");
        sb.append("-------------------------------------------------------------\n");
        if (report.heuristicRejected().isEmpty()) {
            sb.append("  (none)\n");
        } else {
            for (HeuristicRejected h : report.heuristicRejected()) {
                sb.append("  ").append(h.itemId()).append("\t('").append(h.keyword()).append("')\n");
            }
        }

        sb.append("\nUnrecognized: ").append(report.unrecognized())
                .append("  (no adapter claimed them and no keyword matched)\n");

        sb.append("\nAnything above that is functional gear rather than documentation should go in\n");
        sb.append("absorbExclusionItems / absorbExclusionMods, or the #guidetome:absorb_blocklist tag.\n");
        sb.append("Functional-item safety is not configurable: neither #guidetome:guide_books nor\n");
        sb.append("extraBookItemIds can override it.\n");
        return sb.toString();
    }

    /** Writes {@link #render} to {@code target}. */
    public static void write(Report report, Path target) throws IOException {
        Path parent = target.getParent();
        if (parent != null) Files.createDirectories(parent);
        Files.writeString(target, render(report), StandardCharsets.UTF_8);
    }
}
