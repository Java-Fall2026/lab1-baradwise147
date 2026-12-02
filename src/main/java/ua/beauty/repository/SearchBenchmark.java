package ua.beauty.repository;

import ua.beauty.model.BeautyService;
import ua.beauty.model.ServiceCategory;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Benchmarks Map-based search (via {@link GenericRepository#findByIdentity})
 * against a linear List scan for a large collection of {@link BeautyService} items.
 *
 * <p>Three scenarios are measured:
 * <ol>
 *   <li>Target is the first element (best case for linear scan)</li>
 *   <li>Target is the last element (worst case for linear scan)</li>
 *   <li>Target is absent (full traversal for linear scan)</li>
 * </ol>
 *
 * <p>All three scenarios are warmed up thoroughly before timing. Because a single Map lookup
 * is shorter than the timer tick, each run measures a batch of lookups ({@value #MAP_BATCH} for Map,
 * {@value #LIST_BATCH} for List) and divides by the batch size. The median across {@value #RUNS}
 * runs is reported.</p>
 */
public class SearchBenchmark {

    private static final int SIZE = 100_000;
    private static final int MAP_WARMUP = 20_000;
    private static final int LIST_WARMUP = 50;
    private static final int MAP_BATCH = 50_000;
    private static final int LIST_BATCH = 100;
    private static final int RUNS = 7;

    /** Prevents JIT dead-code elimination of benchmarked lookups. */
    private static volatile int blackhole;

    public static void main(String[] args) {
        System.out.println("=== SearchBenchmark: Map vs List, N=" + SIZE + " ===\n");

        // Build repository and extract the flat list once — before any timing
        GenericRepository<BeautyService> repo = buildRepository(SIZE);
        List<BeautyService> list = repo.findAll();
        IdentityExtractor<BeautyService> extractor = BeautyService::getServiceCode;

        String firstId  = list.get(0).getServiceCode();
        String lastId   = list.get(SIZE - 1).getServiceCode();
        String absentId = "SRV-MISSING";

        // Warm-up all three scenarios for both Map and List
        warmUp(repo, list, extractor, firstId, lastId, absentId);

        System.out.printf("%-30s %14s %14s%n", "Scenario", "Map (ns/op)", "List (ns/op)");
        System.out.println("-".repeat(60));

        measure("First element (best case)", repo, list, firstId,  extractor, MAP_BATCH, MAP_BATCH);
        measure("Last element (worst case)", repo, list, lastId,   extractor, MAP_BATCH, LIST_BATCH);
        measure("Absent element (miss)",     repo, list, absentId, extractor, MAP_BATCH, LIST_BATCH);

        System.out.println();
        System.out.println("Conclusion:");
        System.out.println("  Map lookup is O(1) and takes nearly the same time across all three scenarios.");
        System.out.println("  List linear scan is O(n): comparable to Map for the first element,");
        System.out.println("  but orders of magnitude slower for the last and absent elements.");
    }

    private static void warmUp(GenericRepository<BeautyService> repo,
                               List<BeautyService> list,
                               IdentityExtractor<BeautyService> extractor,
                               String... targetIds) {
        int sink = 0;
        for (String id : targetIds) {
            for (int i = 0; i < MAP_WARMUP; i++) {
                if (repo.findByIdentity(id).isPresent()) {
                    sink++;
                }
            }
            for (int i = 0; i < LIST_WARMUP; i++) {
                if (linearSearch(list, id, extractor).isPresent()) {
                    sink++;
                }
            }
        }
        blackhole = sink;
    }

    private static void measure(String label,
                                GenericRepository<BeautyService> repo,
                                List<BeautyService> list,
                                String identity,
                                IdentityExtractor<BeautyService> extractor,
                                int mapBatch,
                                int listBatch) {
        double[] mapSamples = new double[RUNS];
        double[] listSamples = new double[RUNS];
        int sink = 0;

        for (int run = 0; run < RUNS; run++) {
            long t0 = System.nanoTime();
            for (int i = 0; i < mapBatch; i++) {
                if (repo.findByIdentity(identity).isPresent()) {
                    sink++;
                }
            }
            long t1 = System.nanoTime();

            for (int i = 0; i < listBatch; i++) {
                if (linearSearch(list, identity, extractor).isPresent()) {
                    sink++;
                }
            }
            long t2 = System.nanoTime();

            mapSamples[run] = (double) (t1 - t0) / mapBatch;
            listSamples[run] = (double) (t2 - t1) / listBatch;
        }
        blackhole = sink;

        Arrays.sort(mapSamples);
        Arrays.sort(listSamples);
        double mapMedian = mapSamples[RUNS / 2];
        double listMedian = listSamples[RUNS / 2];

        System.out.printf(Locale.ROOT, "%-30s %14.1f %14.1f%n", label, mapMedian, listMedian);
    }

    /**
     * Generic linear search over a list using an {@link IdentityExtractor}.
     *
     * @param items     the list to scan
     * @param identity  the identity to look for
     * @param extractor how to obtain the identity from each element
     * @param <E>       the element type
     * @return an {@link Optional} with the first matching element, or empty
     */
    private static <E> Optional<E> linearSearch(List<E> items,
                                                String identity,
                                                IdentityExtractor<E> extractor) {
        for (E item : items) {
            if (identity.equals(extractor.identityOf(item))) {
                return Optional.of(item);
            }
        }
        return Optional.empty();
    }

    /**
     * Builds a {@link GenericRepository} pre-populated with {@code count} generated services.
     */
    private static GenericRepository<BeautyService> buildRepository(int count) {
        GenericRepository<BeautyService> repo =
                new GenericRepository<>(BeautyService.class, BeautyService::getServiceCode);

        ServiceCategory[] categories = ServiceCategory.values();
        for (int i = 0; i < count; i++) {
            String code = String.format("SRV-%06d", i);
            ServiceCategory cat = categories[i % categories.length];
            repo.add(new BeautyService(code, "Service " + i, cat, 30 + (i % 90), 100.0 + i));
        }
        return repo;
    }
}
