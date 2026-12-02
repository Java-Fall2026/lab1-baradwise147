package ua.beauty;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.beauty.model.BeautyClient;
import ua.beauty.model.BeautyService;
import ua.beauty.model.ServiceCategory;
import ua.beauty.repository.ClientRepository;
import ua.beauty.repository.ServiceRepository;
import ua.beauty.repository.SortOrder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for Lab 5: Comparable, Comparator, TreeSet behavior,
 * Stream API search, grouping, aggregation, and single-use stream semantics.
 */
class Lab5StreamAndSortingTest {

    private ServiceRepository serviceRepo;
    private ClientRepository clientRepo;

    @BeforeEach
    void setUp() {
        serviceRepo = new ServiceRepository();
        serviceRepo.add(new BeautyService("SRV-M02", "French Manicure", ServiceCategory.MANICURE, 75, 650.0));
        serviceRepo.add(new BeautyService("SRV-H01", "Classic Haircut", ServiceCategory.HAIRCUT, 45, 450.0));
        serviceRepo.add(new BeautyService("SRV-M01", "Gel Manicure", ServiceCategory.MANICURE, 60, 550.0));
        serviceRepo.add(new BeautyService("SRV-S01", "Aroma Massage", ServiceCategory.MASSAGE, 90, 1200.0));
        serviceRepo.add(new BeautyService("SRV-H02", "Evening Haircut Styling", ServiceCategory.HAIRCUT, 90, 850.0));

        clientRepo = new ClientRepository();
        clientRepo.add(new BeautyClient("+380671112233", "Олена Мороз", LocalDate.of(1995, 3, 14)));
        clientRepo.add(new BeautyClient("+380509998877", "Анна Лисенко", LocalDate.of(2000, 11, 5)));
        clientRepo.add(new BeautyClient("+380675554433", "Марія Коваль", LocalDate.of(2000, 11, 5)));
        clientRepo.add(new BeautyClient("+380631234567", "Дарія Ткач", LocalDate.of(1988, 7, 22)));
    }

    // ------------------------------------------------------------------
    // 1. Natural order via Collections.sort + consistency with equals
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Collections.sort uses natural order (Comparable) consistently with equals for BeautyService and BeautyClient")
    void naturalOrder_collectionsSortProducesExpectedSequence() {
        List<BeautyService> services = new ArrayList<>(serviceRepo.findAll());
        Collections.sort(services);

        List<String> codes = services.stream().map(BeautyService::getServiceCode).toList();
        assertEquals(List.of("SRV-H01", "SRV-H02", "SRV-M01", "SRV-M02", "SRV-S01"), codes);

        BeautyService sameCode = new BeautyService("SRV-H01", "Another Name", ServiceCategory.HAIRCUT, 30, 300.0);
        assertEquals(0, services.get(0).compareTo(sameCode));
        assertEquals(services.get(0), sameCode);

        List<BeautyClient> clients = new ArrayList<>(clientRepo.findAll());
        Collections.sort(clients);

        List<String> names = clients.stream().map(BeautyClient::name).toList();
        assertEquals(List.of("Анна Лисенко", "Дарія Ткач", "Марія Коваль", "Олена Мороз"), names);

        BeautyClient sameNameDifferentPhone = new BeautyClient(
                "+380991112233", "Анна Лисенко", LocalDate.of(2000, 11, 5));
        assertNotEquals(0, clients.get(0).compareTo(sameNameDifferentPhone),
                "Different phones must not compare as 0 to remain consistent with record equals");
    }

    // ------------------------------------------------------------------
    // 2. Multi-level comparator breaks ties by second key
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Multi-level comparators order items with equal primary key by secondary key")
    void multiLevelComparator_ordersBySecondaryKeyOnTie() {
        List<BeautyService> sortedServices = serviceRepo.findAllSortedByCategoryAndPriceDesc();
        // Within HAIRCUT: SRV-H02 (850.0) must precede SRV-H01 (450.0)
        // Within MANICURE: SRV-M02 (650.0) must precede SRV-M01 (550.0)
        List<String> codes = sortedServices.stream().map(BeautyService::getServiceCode).toList();
        assertEquals(List.of("SRV-H02", "SRV-H01", "SRV-M02", "SRV-M01", "SRV-S01"), codes);

        List<BeautyClient> sortedClients = clientRepo.findAllSortedByBirthDateDescThenName();
        // Two clients born on 2000-11-05: Анна Лисенко must precede Марія Коваль
        List<String> names = sortedClients.stream().map(BeautyClient::name).toList();
        assertEquals(List.of("Анна Лисенко", "Марія Коваль", "Олена Мороз", "Дарія Ткач"), names);
    }

    // ------------------------------------------------------------------
    // 3. findAllSortedByIdentity ASC vs DESC are mutually reversed
    // ------------------------------------------------------------------
    @Test
    @DisplayName("findAllSortedByIdentity in ASC and DESC produce mutually reversed lists")
    void findAllSortedByIdentity_ascAndDescAreReversed() {
        List<BeautyService> asc = serviceRepo.findAllSortedByIdentity(SortOrder.ASC);
        List<BeautyService> desc = serviceRepo.findAllSortedByIdentity(SortOrder.DESC);

        List<BeautyService> reversedDesc = new ArrayList<>(desc);
        Collections.reverse(reversedDesc);

        assertEquals(asc, reversedDesc);
        assertEquals("SRV-H01", asc.get(0).getServiceCode());
        assertEquals("SRV-S01", desc.get(0).getServiceCode());
    }

    // ------------------------------------------------------------------
    // 4. Fractional prices differing by less than 1.0 sort properly
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Services with fractional price difference less than 1.0 are sorted accurately")
    void sortByPrice_fractionalDifferenceLessThanOne_sortedCorrectly() {
        ServiceRepository fractionalRepo = new ServiceRepository();
        BeautyService slightlyMore = new BeautyService("SRV-A01", "Service A", ServiceCategory.HAIRCUT, 30, 199.75);
        BeautyService slightlyLess = new BeautyService("SRV-B01", "Service B", ServiceCategory.HAIRCUT, 30, 199.25);
        BeautyService middle = new BeautyService("SRV-C01", "Service C", ServiceCategory.HAIRCUT, 30, 199.50);

        fractionalRepo.add(slightlyMore);
        fractionalRepo.add(slightlyLess);
        fractionalRepo.add(middle);

        List<BeautyService> sorted = fractionalRepo.findAllSortedByPrice();
        assertEquals(List.of("SRV-B01", "SRV-C01", "SRV-A01"),
                sorted.stream().map(BeautyService::getServiceCode).toList());
    }

    // ------------------------------------------------------------------
    // 5. TreeSet with comparator inconsistent with equals drops second item
    // ------------------------------------------------------------------
    @Test
    @DisplayName("TreeSet with price-only comparator treats distinct equal-price services as duplicates")
    void treeSet_comparatorInconsistentWithEquals_keepsSingleElement() {
        BeautyService s1 = new BeautyService("SRV-T01", "Basic Trim", ServiceCategory.HAIRCUT, 30, 500.0);
        BeautyService s2 = new BeautyService("SRV-T02", "Express Nails", ServiceCategory.MANICURE, 40, 500.0);

        assertNotEquals(s1, s2, "Two services with different codes must not be equal");

        Comparator<BeautyService> byPriceOnly = Comparator.comparingDouble(BeautyService::getPrice);
        Set<BeautyService> treeSet = new TreeSet<>(byPriceOnly);
        assertTrue(treeSet.add(s1));
        assertFalse(treeSet.add(s2), "TreeSet rejects second item because comparator returns 0");
        assertEquals(1, treeSet.size());
    }

    // ------------------------------------------------------------------
    // 6. Search by text match, range, and two conditions (ServiceRepository)
    // ------------------------------------------------------------------
    @Test
    @DisplayName("ServiceRepository searches filter by text, inclusive price range, and two conditions accurately")
    void serviceSearches_returnExactExpectedMatches() {
        // Text search (case-insensitive)
        List<BeautyService> manicures = serviceRepo.findByNameContaining("manicure");
        assertEquals(List.of("SRV-M01", "SRV-M02"),
                manicures.stream().map(BeautyService::getServiceCode).toList());

        // Price range: 450.0 and 650.0 are boundaries (included); 850.0 and 1200.0 excluded
        List<BeautyService> inRange = serviceRepo.findByPriceRange(450.0, 650.0);
        assertEquals(List.of("SRV-H01", "SRV-M01", "SRV-M02"),
                inRange.stream().map(BeautyService::getServiceCode).toList());
        assertTrue(inRange.stream().allMatch(s -> s.getPrice() >= 450.0 && s.getPrice() <= 650.0));

        // Two conditions: HAIRCUT AND duration <= 60 -> only SRV-H01 (45m), NOT SRV-H02 (90m) and NOT SRV-M01 (MANICURE, 60m)
        List<BeautyService> shortHaircuts = serviceRepo.findByCategoryAndMaxDuration(ServiceCategory.HAIRCUT, 60);
        assertEquals(List.of("SRV-H01"),
                shortHaircuts.stream().map(BeautyService::getServiceCode).toList());
    }

    // ------------------------------------------------------------------
    // 7. Search by text match, date range, and two conditions (ClientRepository)
    // ------------------------------------------------------------------
    @Test
    @DisplayName("ClientRepository searches filter by name, inclusive birth date range, and two conditions accurately")
    void clientSearches_returnExactExpectedMatches() {
        // Text match
        List<BeautyClient> foundByName = clientRepo.findByNameContaining("олена");
        assertEquals(1, foundByName.size());
        assertEquals("+380671112233", foundByName.get(0).phone());

        // Date range: excludes 1988 and 2000-11-05
        List<BeautyClient> nineties = clientRepo.findByBirthDateRange(
                LocalDate.of(1990, 1, 1), LocalDate.of(1999, 12, 31));
        assertEquals(List.of("+380671112233"),
                nineties.stream().map(BeautyClient::phone).toList());

        // Two conditions: phone starts with "+38067" AND born after 1996-01-01
        // Excludes +380671112233 (born 1995) and +380509998877 (born 2000, wrong prefix)
        List<BeautyClient> youngKyivstar = clientRepo.findByPhonePrefixAndBornAfter(
                "+38067", LocalDate.of(1996, 1, 1));
        assertEquals(List.of("+380675554433"),
                youngKyivstar.stream().map(BeautyClient::phone).toList());
    }

    // ------------------------------------------------------------------
    // 8. Single-object search returns Optional.empty() when absent
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Single-object search methods return Optional.empty() when no match exists")
    void singleObjectSearch_returnsEmptyWhenNoMatch() {
        Optional<BeautyService> noFacial = serviceRepo.findCheapestInCategory(ServiceCategory.FACIAL);
        assertTrue(noFacial.isEmpty());

        Optional<BeautyService> cheapestHaircut = serviceRepo.findCheapestInCategory(ServiceCategory.HAIRCUT);
        assertEquals("SRV-H01", cheapestHaircut.map(BeautyService::getServiceCode).orElseThrow());

        Optional<BeautyClient> noClient = clientRepo.findFirstByNamePrefix("Зіна");
        assertTrue(noClient.isEmpty());
    }

    // ------------------------------------------------------------------
    // 9. groupingBy produces expected groups, sizes, and aggregates
    // ------------------------------------------------------------------
    @Test
    @DisplayName("groupingBy produces expected group count, sizes, averages, and counts")
    void groupingBy_producesExpectedGroupsAndAggregates() {
        Map<ServiceCategory, List<BeautyService>> byCategory = serviceRepo.groupByCategory();
        assertEquals(3, byCategory.size());
        assertEquals(2, byCategory.get(ServiceCategory.HAIRCUT).size());
        assertEquals(2, byCategory.get(ServiceCategory.MANICURE).size());
        assertEquals(1, byCategory.get(ServiceCategory.MASSAGE).size());

        Map<ServiceCategory, Double> avgPrices = serviceRepo.averagePriceByCategory();
        assertEquals(650.0, avgPrices.get(ServiceCategory.HAIRCUT), 0.001);
        assertEquals(600.0, avgPrices.get(ServiceCategory.MANICURE), 0.001);
        assertEquals(1200.0, avgPrices.get(ServiceCategory.MASSAGE), 0.001);

        Map<Integer, Long> clientsByYear = clientRepo.countByBirthYear();
        assertEquals(3, clientsByYear.size());
        assertEquals(2L, clientsByYear.get(2000));
        assertEquals(1L, clientsByYear.get(1995));
    }

    // ------------------------------------------------------------------
    // 10. Aggregation on empty repository does not crash
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Aggregation and grouping on an empty repository return meaningful defaults without throwing")
    void aggregationOnEmptyRepository_returnsZeroAndEmptyMaps() {
        ServiceRepository emptyRepo = new ServiceRepository();

        assertEquals(0.0, emptyRepo.calculateTotalPrice(), 0.0001);
        assertTrue(emptyRepo.groupByCategory().isEmpty());
        assertTrue(emptyRepo.averagePriceByCategory().isEmpty());
        assertTrue(emptyRepo.findDistinctCategories().isEmpty());
    }

    // ------------------------------------------------------------------
    // 11. Reusing a consumed Stream throws IllegalStateException
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Consuming a Stream returned by repository.stream() twice throws IllegalStateException")
    void stream_reusingAfterTerminalOperation_throwsIllegalStateException() {
        Stream<BeautyService> stream = serviceRepo.stream();
        assertEquals(5, stream.count());

        assertThrows(IllegalStateException.class, stream::toList);
    }

    // ------------------------------------------------------------------
    // 12. distinct and limit operations behave as expected
    // ------------------------------------------------------------------
    @Test
    @DisplayName("findDistinctCategories, findDistinctBirthYears, and findTopExpensive apply distinct and limit")
    void distinctAndLimit_returnExpectedResults() {
        assertEquals(List.of(ServiceCategory.HAIRCUT, ServiceCategory.MANICURE, ServiceCategory.MASSAGE),
                serviceRepo.findDistinctCategories());

        assertEquals(List.of(1988, 1995, 2000), clientRepo.findDistinctBirthYears());

        List<BeautyService> top2 = serviceRepo.findTopExpensive(2);
        assertEquals(List.of("SRV-S01", "SRV-H02"),
                top2.stream().map(BeautyService::getServiceCode).toList());
    }
}
