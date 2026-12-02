package ua.beauty;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.beauty.config.AppConfig;
import ua.beauty.io.DataLoader;
import ua.beauty.io.FileStorage;
import ua.beauty.io.LoadResult;
import ua.beauty.model.BeautyClient;
import ua.beauty.model.BeautyService;
import ua.beauty.repository.ClientRepository;
import ua.beauty.repository.ServiceRepository;
import ua.beauty.web.ApiServer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * Main entry point for Lab 7 (Embedded Jetty REST API Server).
 * Reads port and data paths from {@code app.properties}, loads repositories via {@link DataLoader},
 * starts {@link ApiServer}, and persists modified repository state on JVM shutdown.
 */
public class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    public static void main(String[] args) throws Exception {
        System.setOut(new java.io.PrintStream(System.out, true, StandardCharsets.UTF_8));

        System.out.println("======================================================================");
        System.out.println("   ЛАБОРАТОРНА РОБОТА №7: SERVLET ТА REST API (JETTY 12)");
        System.out.println("   Варіант 11: Салон краси та СПА");
        System.out.println("======================================================================\n");

        AppConfig config = AppConfig.loadDefault();
        int port = config.getRequiredInt("server.port");
        Path servicesPath = config.getRequiredPath("data.services.path");
        Path clientsPath = config.getRequiredPath("data.clients.path");
        Path servicesExportPath = config.getRequiredPath("data.services.export.path");
        Path clientsExportPath = config.getRequiredPath("data.clients.export.path");

        ServiceRepository serviceRepo = new ServiceRepository();
        ClientRepository clientRepo = new ClientRepository();

        try (DataLoader loader = new DataLoader()) {
            LoadResult servicesResult = loader.load(servicesPath, BeautyService.class, serviceRepo);
            LoadResult clientsResult = loader.load(clientsPath, BeautyClient.class, clientRepo);

            System.out.printf("Послуги (%s)  → прочитано: %d, додано: %d, відкинуто: %d%n",
                    servicesPath, servicesResult.totalRead(), servicesResult.added(), servicesResult.rejectedCount());
            System.out.printf("Клієнти (%s) → прочитано: %d, додано: %d, відкинуто: %d%n%n",
                    clientsPath, clientsResult.totalRead(), clientsResult.added(), clientsResult.rejectedCount());
        }

        ApiServer server = new ApiServer(port, serviceRepo, clientRepo);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("Shutdown signal received: stopping server and saving repository state");
            try {
                server.stop();
            } catch (Exception e) {
                log.error("Error stopping ApiServer during shutdown", e);
            }
            try {
                new FileStorage<>(BeautyService.class).save(servicesExportPath, serviceRepo.findAll());
                new FileStorage<>(BeautyClient.class).save(clientsExportPath, clientRepo.findAll());
                log.info("Saved {} services to '{}' and {} clients to '{}'",
                        serviceRepo.size(), servicesExportPath, clientRepo.size(), clientsExportPath);
            } catch (Exception e) {
                log.error("Failed to save repositories during shutdown", e);
            }
        }, "api-shutdown-hook"));

        server.start();
        String baseUrl = "http://localhost:" + server.port();
        System.out.println("REST API сервер успішно запущено!");
        System.out.println("  Базова адреса : " + baseUrl);
        System.out.println("  Послуги       : " + baseUrl + "/api/services");
        System.out.println("  Статистика    : " + baseUrl + "/api/services/stats");
        System.out.println("  Клієнти       : " + baseUrl + "/api/clients");
        System.out.println("  Статистика    : " + baseUrl + "/api/clients/stats");
        System.out.println("\nНатисніть Ctrl+C для зупинки сервера та збереження стану репозиторіїв...");

        server.join();
    }
}
