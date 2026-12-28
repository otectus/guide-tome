package com.otectus.guidetome.impl;

import com.otectus.guidetome.GuideTome;
import com.otectus.guidetome.api.BookKey;
import com.otectus.guidetome.api.GuideTomeAPI;
import com.otectus.guidetome.integration.HeuristicBookAdapter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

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
 * Sweeps the item registry and classifies what the current configuration would absorb, block, or
 * reject, reusing the real absorption policy and adapter chain.
 */
public final class AbsorptionScan {

    private AbsorptionScan() {}

    /** One item the current configuration would absorb, and the adapter that would claim it. */
    public record Absorbed(ResourceLocation itemId, ResourceLocation systemId) {}

    /** One item the global safety gate would refuse, and why. */
    public record Excluded(ResourceLocation itemId, AbsorptionPolicy.Reason reason) {}

    /** One item the functional-item detector refused. */
    public record FunctionalExcluded(ResourceLocation itemId,
                                     AbsorptionPolicy.Reason policyReason,
                                     FunctionalItemDetector.Reason detectorReason) {}

    /** One item whose name matched a documentation keyword but which no adapter ended up claiming. */
    public record HeuristicRejected(ResourceLocation itemId, String keyword) {}

    public record Report(int scanned,
                         List<Absorbed> absorbed,
                         List<Excluded> excluded,
                         Map<ResourceLocation, Integer> byAdapter,
                         Map<String, Integer> byNamespace,
                         List<FunctionalExcluded> functional,
                         List<HeuristicRejected> heuristicRejected,
                         int unrecognized) {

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

        public List<Absorbed> inNamespace(String namespace) {
            return absorbed.stream()
                    .filter(a -> a.itemId().getNamespace().equals(namespace))
                    .toList();
        }
    }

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

        for (Map.Entry<ResourceKey<Item>, Item> entry : BuiltInRegistries.ITEM.entrySet()) {
            ResourceLocation itemId = entry.getKey().location();
            Item item = entry.getValue();
            if (item == null) continue;

            ItemStack stack;
            try {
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
                functional.add(new FunctionalExcluded(itemId, decision.reason(),
                        FunctionalItemDetector.evaluate(stack).reason()));
            } else if (decision.excluded()) {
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

    private static HeuristicBookAdapter registeredHeuristic() {
        for (var adapter : GuideTomeAPI.allAdapters()) {
            if (adapter instanceof HeuristicBookAdapter h) return h;
        }
        return null;
    }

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

    public static void write(Report report, Path target) throws IOException {
        Path parent = target.getParent();
        if (parent != null) Files.createDirectories(parent);
        Files.writeString(target, render(report), StandardCharsets.UTF_8);
    }
}
