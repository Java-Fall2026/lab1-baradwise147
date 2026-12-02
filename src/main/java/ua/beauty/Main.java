package ua.beauty;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.beauty.io.ServiceLoader;
import ua.beauty.model.BeautyClient;
import ua.beauty.model.BeautyService;
import ua.beauty.model.Master;
import ua.beauty.model.ServiceCategory;
import ua.beauty.repository.ClientRepository;
import ua.beauty.repository.GenericRepository;
import ua.beauty.repository.ServiceRepository;
import ua.beauty.repository.SortOrder;
import ua.beauty.util.BeautyUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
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

/**
 * Main demonstration class for Lab 5 (Comparable, Comparator, and Stream API).
 */
public class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    public static void main(String[] args) {
        System.setOut(new java.io.PrintStream(System.out, true, StandardCharsets.UTF_8));

        System.out.println("======================================================================");
        System.out.println("   ЛАБОРАТОРНА РОБОТА №5: COMPARABLE, COMPARATOR ТА STREAM API");
        System.out.println("   Варіант 11: Салон краси та СПА");
        System.out.println("======================================================================\n");

        // ----------------------------------------------------------------
        // 1. Populating two domain repositories
        // ----------------------------------------------------------------
        System.out.println("--- 1. Наповнення доменних репозиторіїв ServiceRepository та ClientRepository ---");
        ServiceRepository serviceRepo = new ServiceRepository();
        ServiceLoader loader = new ServiceLoader();
        serviceRepo.addAll(loader.loadFromFile(Path.of("data", "services.csv")));
        serviceRepo.add(new BeautyService("SRV-H02", "Evening Haircut", ServiceCategory.HAIRCUT, 90, 450.75));
        serviceRepo.add(new BeautyService("SRV-H03", "Kids Haircut", ServiceCategory.HAIRCUT, 30, 450.25));

        ClientRepository clientRepo = new ClientRepository();
        clientRepo.add(new BeautyClient("+380671112233", "Олена Мороз", LocalDate.of(1995, 3, 14)));
        clientRepo.add(new BeautyClient("+380509998877", "Анна Лисенко", LocalDate.of(2000, 11, 5)));
        clientRepo.add(new BeautyClient("+380675554433", "Марія Коваль", LocalDate.of(2000, 11, 5)));
        clientRepo.add(new BeautyClient("+380631234567", "Катерина Ткач", LocalDate.of(1988, 7, 22)));
        clientRepo.add(new BeautyClient("+380672223344", "Дарія Мельник", LocalDate.of(1998, 1, 19)));

        GenericRepository<Master> masterRepo = new GenericRepository<>(Master.class, Master::employeeId);
        masterRepo.add(new Master("EMP-001", "Іванна Шевченко", ServiceCategory.HAIRCUT));
        masterRepo.add(new Master("EMP-002", "Катерина Бойко", ServiceCategory.MANICURE));

        System.out.printf("Послуг: %d | Клієнтів: %d | Майстрів: %d%n%n",
                serviceRepo.size(), clientRepo.size(), masterRepo.size());

        // Identity lookup (found + not found) across all three repositories
        System.out.println("--- 1.1. Пошук за ідентифікатором (знайдено / не знайдено) для всіх трьох репозиторіїв ---");
        System.out.println("ServiceRepository [SRV-H01]: " + serviceRepo.findByIdentity("SRV-H01")
                .map(BeautyService::getName).orElse("не знайдено"));
        System.out.println("ServiceRepository [SRV-999]: " + serviceRepo.findByIdentity("SRV-999")
                .map(BeautyService::getName).orElse("не знайдено"));

        System.out.println("ClientRepository  [+380671112233]: " + clientRepo.findByIdentity("+380671112233")
                .map(BeautyClient::name).orElse("не знайдено"));
        System.out.println("ClientRepository  [+380000000000]: " + clientRepo.findByIdentity("+380000000000")
                .map(BeautyClient::name).orElse("не знайдено"));

        System.out.println("MasterRepository  [EMP-001]: " + masterRepo.findByIdentity("EMP-001")
                .map(Master::fullName).orElse("не знайдено"));
        System.out.println("MasterRepository  [EMP-999]: " + masterRepo.findByIdentity("EMP-999")
                .map(Master::fullName).orElse("не знайдено") + "\n");

        // ----------------------------------------------------------------
        // 2. Natural order and domain comparators (including multi-level)
        // ----------------------------------------------------------------
        System.out.println("--- 2. Сортування за природним порядком (Comparable) та доменними компараторами ---");

        List<BeautyService> naturalServices = new ArrayList<>(serviceRepo.findAll());
        Collections.sort(naturalServices);
        System.out.println("Природний порядок послуг (за serviceCode):");
        naturalServices.forEach(s -> System.out.printf("  %s | %-20s | %s%n",
                s.getServiceCode(), s.getName(), BeautyUtils.formatMoney(s.getPrice())));

        System.out.println("\nСортування послуг за ціною ASC (включно з дробовими 450.00 / 450.25 / 450.75):");
        serviceRepo.findAllSortedByPrice().forEach(s -> System.out.printf("  %-8s | %-20s | %s%n",
                s.getServiceCode(), s.getName(), BeautyUtils.formatMoney(s.getPrice())));

        System.out.println("\nБагаторівневе сортування послуг (category ASC → price DESC):");
        serviceRepo.findAllSortedByCategoryAndPriceDesc().forEach(s -> System.out.printf(
                "  %-10s | %-8s | %-20s | %s%n",
                s.getCategory(), s.getServiceCode(), s.getName(), BeautyUtils.formatMoney(s.getPrice())));

        System.out.println("\nБагаторівневе сортування клієнтів (birthDate DESC → name ASC):");
        clientRepo.findAllSortedByBirthDateDescThenName().forEach(c -> System.out.printf(
                "  %s | %-16s | %s%n", c.birthDate(), c.name(), c.phone()));
        System.out.println();

        // ----------------------------------------------------------------
        // 3. findAllSortedByIdentity in both directions
        // ----------------------------------------------------------------
        System.out.println("--- 3. Сортування за ключами репозиторію: findAllSortedByIdentity(ASC / DESC) ---");
        List<String> ascIds = serviceRepo.findAllSortedByIdentity(SortOrder.ASC).stream()
                .map(BeautyService::getServiceCode).toList();
        List<String> descIds = serviceRepo.findAllSortedByIdentity(SortOrder.DESC).stream()
                .map(BeautyService::getServiceCode).toList();
        System.out.println("ASC : " + ascIds);
        System.out.println("DESC: " + descIds + "\n");

        // ----------------------------------------------------------------
        // 4. TreeSet with a comparator inconsistent with equals
        // ----------------------------------------------------------------
        System.out.println("--- 4. Поведінка TreeSet із компаратором лише за ціною (не узгодженим із equals) ---");
        BeautyService trim = new BeautyService("SRV-T01", "Basic Trim", ServiceCategory.HAIRCUT, 30, 500.0);
        BeautyService polish = new BeautyService("SRV-T02", "Express Polish", ServiceCategory.MANICURE, 30, 500.0);

        Comparator<BeautyService> priceOnly = Comparator.comparingDouble(BeautyService::getPrice);
        Set<BeautyService> priceTreeSet = new TreeSet<>(priceOnly);
        priceTreeSet.add(trim);
        priceTreeSet.add(polish);

        System.out.println("Об'єкти рівні за equals()? " + trim.equals(polish));
        System.out.println("Компаратор повернув compare(trim, polish) = " + priceOnly.compare(trim, polish));
        System.out.println("Додано 2 різні об'єкти з однаковою ціною 500.00 грн → розмір TreeSet: "
                + priceTreeSet.size() + " (залишився: " + priceTreeSet.iterator().next().getServiceCode() + ")\n");

        // ----------------------------------------------------------------
        // 5. Stream API searches across both repositories
        // ----------------------------------------------------------------
        System.out.println("--- 5. Пошук через Stream API за всіма реалізованими критеріями ---");

        System.out.println("Послуги з текстом 'manicure': " +
                serviceRepo.findByNameContaining("manicure").stream().map(BeautyService::getName).toList());

        System.out.println("Послуги у діапазоні цін [450.0, 650.0]: " +
                serviceRepo.findByPriceRange(450.0, 650.0).stream()
                        .map(s -> s.getServiceCode() + " (" + s.getPrice() + ")").toList());

        System.out.println("Послуги HAIRCUT тривалістю <= 45 хв: " +
                serviceRepo.findByCategoryAndMaxDuration(ServiceCategory.HAIRCUT, 45).stream()
                        .map(BeautyService::getName).toList());

        System.out.println("Унікальні категорії послуг (distinct): " + serviceRepo.findDistinctCategories());
        System.out.println("Топ-3 найдорожчі послуги (limit): " +
                serviceRepo.findTopExpensive(3).stream()
                        .map(s -> s.getName() + " (" + BeautyUtils.formatMoney(s.getPrice()) + ")").toList());

        System.out.println("Клієнти з текстом 'олена': " +
                clientRepo.findByNameContaining("олена").stream().map(BeautyClient::name).toList());

        System.out.println("Клієнти народжені у [1995-01-01, 2000-12-31]: " +
                clientRepo.findByBirthDateRange(LocalDate.of(1995, 1, 1), LocalDate.of(2000, 12, 31))
                        .stream().map(BeautyClient::name).toList());

        System.out.println("Клієнти з номером +38067* і народжені після 1996-01-01: " +
                clientRepo.findByPhonePrefixAndBornAfter("+38067", LocalDate.of(1996, 1, 1))
                        .stream().map(BeautyClient::name).toList());
        System.out.println("Унікальні роки народження клієнтів: " + clientRepo.findDistinctBirthYears() + "\n");

        // ----------------------------------------------------------------
        // 6. Optional unpacking without isPresent() + get()
        // ----------------------------------------------------------------
        System.out.println("--- 6. Робота з Optional без isPresent() + get() ---");
        serviceRepo.findCheapestInCategory(ServiceCategory.HAIRCUT)
                .ifPresent(s -> System.out.println("Найдешевша стрижка: " + s.getName()
                        + " — " + BeautyUtils.formatMoney(s.getPrice())));

        Optional<BeautyClient> missingClient = clientRepo.findFirstByNamePrefix("Зіна");
        String clientLabel = missingClient
                .map(BeautyClient::name)
                .orElse("клієнта з таким ім'ям не знайдено");
        System.out.println("Пошук клієнта на префікс 'Зіна' (map + orElse): " + clientLabel);

        ServiceRepository emptyServiceRepo = new ServiceRepository();
        BeautyService fallback = emptyServiceRepo.findCheapestInCategory(ServiceCategory.MASSAGE)
                .orElseGet(() -> new BeautyService("SRV-DEF", "Default Massage", ServiceCategory.MASSAGE, 60, 700.0));
        System.out.println("Пошук у порожньому репозиторії (orElseGet): " + fallback.getName() + "\n");

        // ----------------------------------------------------------------
        // 7. Grouping and aggregation
        // ----------------------------------------------------------------
        System.out.println("--- 7. Групування (groupingBy) та агрегація ---");
        Map<ServiceCategory, List<BeautyService>> grouped = serviceRepo.groupByCategory();
        System.out.println("Групування послуг за категорією:");
        grouped.forEach((cat, items) -> System.out.printf("  %-10s → %d послуг(и): %s%n",
                cat, items.size(), items.stream().map(BeautyService::getServiceCode).toList()));

        Map<ServiceCategory, Double> avgPrices = serviceRepo.averagePriceByCategory();
        System.out.println("Середня ціна за категорією:");
        avgPrices.forEach((cat, avg) -> System.out.printf("  %-10s → %s%n",
                cat, BeautyUtils.formatMoney(avg)));

        Map<Integer, Long> clientsByYear = clientRepo.countByBirthYear();
        System.out.println("Кількість клієнтів за роком народження: " + clientsByYear);

        double totalCatalogPrice = serviceRepo.calculateTotalPrice();
        System.out.println("Загальна вартість каталогу послуг: " + BeautyUtils.formatMoney(totalCatalogPrice) + "\n");

        // ----------------------------------------------------------------
        // 8. Single-use Stream demonstration
        // ----------------------------------------------------------------
        System.out.println("--- 8. Одноразовість Stream<T> (перехоплення IllegalStateException) ---");
        Stream<BeautyService> serviceStream = serviceRepo.stream();
        long streamCount = serviceStream.count();
        System.out.println("Перший прохід стріму (count): " + streamCount);
        try {
            serviceStream.forEach(s -> System.out.println(s.getName()));
        } catch (IllegalStateException e) {
            System.out.println("Повторний прохід того самого стріму → IllegalStateException: " + e.getMessage());
            log.error("Stream reuse rejected with IllegalStateException: {}", e.getMessage());
        }

        System.out.println("\n--- 9. Логування ---");
        System.out.println("У консолі зафіксовані всі 3 рівні логування SLF4J: INFO (сортування/пошук/агрегація), "
                + "WARN (порожні пошуки/дублікати), ERROR (повторне використання стріму).");
        log.info("Lab 5 demonstration finished successfully");

        System.out.println("\nДемонстрацію Лабораторної роботи №5 успішно завершено!");
    }
}
