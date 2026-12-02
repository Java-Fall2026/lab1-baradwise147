package ua.beauty;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.beauty.config.AppConfig;
import ua.beauty.io.DataLoader;
import ua.beauty.io.FileStorage;
import ua.beauty.io.LoadResult;
import ua.beauty.io.RejectedRecord;
import ua.beauty.model.BeautyClient;
import ua.beauty.model.BeautyService;
import ua.beauty.model.ServiceCategory;
import ua.beauty.repository.ClientRepository;
import ua.beauty.repository.ServiceRepository;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

/**
 * Main demonstration class for Lab 6 (Files, JSON/YAML Serialization, and Jakarta Validation).
 * All file paths are loaded strictly from {@code app.properties} via {@link AppConfig}.
 */
public class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    public static void main(String[] args) {
        System.setOut(new java.io.PrintStream(System.out, true, StandardCharsets.UTF_8));

        System.out.println("======================================================================");
        System.out.println("   ЛАБОРАТОРНА РОБОТА №6: ФАЙЛИ, СЕРІАЛІЗАЦІЯ ТА ВАЛІДАЦІЯ");
        System.out.println("   Варіант 11: Салон краси та СПА");
        System.out.println("======================================================================\n");

        // ----------------------------------------------------------------
        // 1. Read configuration from app.properties (no hardcoded paths)
        // ----------------------------------------------------------------
        System.out.println("--- 1. Читання конфігурації з app.properties ---");
        AppConfig config = AppConfig.loadDefault();
        Path servicesPath = config.getRequiredPath("data.services.path");
        Path clientsPath = config.getRequiredPath("data.clients.path");
        Path brokenPath = config.getRequiredPath("data.broken.path");
        Path servicesExportPath = config.getRequiredPath("data.services.export.path");
        Path clientsExportPath = config.getRequiredPath("data.clients.export.path");

        System.out.println("Шлях до послуг (JSON)  : " + servicesPath);
        System.out.println("Шлях до клієнтів (YAML): " + clientsPath);
        System.out.println("Шлях до битого файлу   : " + brokenPath);
        System.out.println("Шлях експорту послуг   : " + servicesExportPath);
        System.out.println("Шлях експорту клієнтів : " + clientsExportPath + "\n");

        ServiceRepository serviceRepo = new ServiceRepository();
        ClientRepository clientRepo = new ClientRepository();

        try (DataLoader loader = new DataLoader()) {
            // ----------------------------------------------------------------
            // 2 & 3. Load both JSON and YAML files with summary + rejected lines
            // ----------------------------------------------------------------
            System.out.println("--- 2. Завантаження послуг із JSON-файлу (з валідацією та відбраковкою) ---");
            LoadResult servicesResult = loader.load(servicesPath, BeautyService.class, serviceRepo);
            printLoadSummary("Послуги (JSON)", servicesResult);

            System.out.println("--- 3. Завантаження клієнтів із YAML-файлу (з валідацією та відбраковкою) ---");
            LoadResult clientsResult = loader.load(clientsPath, BeautyClient.class, clientRepo);
            printLoadSummary("Клієнти (YAML)", clientsResult);

            // ----------------------------------------------------------------
            // 4. Attempt to load broken.json (must not crash the application)
            // ----------------------------------------------------------------
            System.out.println("--- 4. Спроба завантажити синтаксично пошкоджений файл ---");
            LoadResult brokenResult = loader.load(brokenPath, BeautyService.class, serviceRepo);
            printLoadSummary("Пошкоджений JSON", brokenResult);
        }

        // ----------------------------------------------------------------
        // 5 & 6. Modify repository, save to new file, reload and compare
        // ----------------------------------------------------------------
        System.out.println("--- 5. Зміна вмісту репозиторіїв, збереження у нові файли та повторне завантаження ---");
        serviceRepo.add(new BeautyService("SRV-N01", "Royal Spa Ritual", ServiceCategory.MASSAGE, 120, 2100.0));
        serviceRepo.removeByIdentity("SRV-F04");
        clientRepo.add(new BeautyClient("+380679990011", "Богдана Шевчук", LocalDate.of(1997, 9, 21)));

        FileStorage<BeautyService> serviceStorage = new FileStorage<>(BeautyService.class);
        FileStorage<BeautyClient> clientStorage = new FileStorage<>(BeautyClient.class);

        try {
            List<BeautyService> servicesToSave = serviceRepo.findAll();
            serviceStorage.save(servicesExportPath, servicesToSave);
            List<BeautyService> reloadedServices = serviceStorage.load(servicesExportPath);
            System.out.printf("JSON експорт послуг: збережено %d, перечитано %d, вміст збігається: %b%n",
                    servicesToSave.size(), reloadedServices.size(), servicesToSave.equals(reloadedServices));

            List<BeautyClient> clientsToSave = clientRepo.findAll();
            clientStorage.save(clientsExportPath, clientsToSave);
            List<BeautyClient> reloadedClients = clientStorage.load(clientsExportPath);
            System.out.printf("YAML експорт клієнтів: збережено %d, перечитано %d, вміст збігається: %b%n",
                    clientsToSave.size(), reloadedClients.size(), clientsToSave.equals(reloadedClients));
        } catch (IOException e) {
            log.error("Failed during save/reload verification: {}", e.getMessage(), e);
            System.out.println("Помилка під час збереження або повторного читання: " + e.getMessage());
        }

        // ----------------------------------------------------------------
        // 7. Logging summary
        // ----------------------------------------------------------------
        System.out.println("\n--- 6. Підсумок логування ---");
        System.out.println("У консолі зафіксовані всі 3 рівні SLF4J: INFO (підсумки завантаження та додавання), "
                + "WARN (відхилені невалідні записи та дублікати), ERROR (пошкоджений JSON-файл).");
        log.info("Lab 6 demonstration completed: services={}, clients={}",
                serviceRepo.size(), clientRepo.size());

        System.out.println("\nДемонстрацію Лабораторної роботи №6 успішно завершено!");
    }

    private static void printLoadSummary(String label, LoadResult result) {
        System.out.printf("%s → прочитано: %d, додано: %d, відкинуто: %d%n",
                label, result.totalRead(), result.added(), result.rejectedCount());
        if (!result.rejected().isEmpty()) {
            System.out.println("Відкинуті записи:");
            for (RejectedRecord rec : result.rejected()) {
                System.out.println("  " + rec.formatLine());
            }
        }
        System.out.println();
    }
}
