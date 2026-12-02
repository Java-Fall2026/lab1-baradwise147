package ua.beauty;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.beauty.io.JsonMapperFactory;
import ua.beauty.model.BeautyClient;
import ua.beauty.model.BeautyService;
import ua.beauty.model.ServiceCategory;
import ua.beauty.repository.ClientRepository;
import ua.beauty.repository.ServiceRepository;
import ua.beauty.web.ApiError;
import ua.beauty.web.ApiServer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end HTTP integration tests for Lab 7 REST API.
 * Starts a real {@link ApiServer} on ephemeral port {@code 0} with fresh repositories before each test
 * and exercises all routes, status codes, UTF-8 encoding, validation, and concurrency via {@link HttpClient}.
 */
@DisplayName("Lab 7 Embedded Jetty REST API Integration Tests")
class Lab7RestApiTest {

    private final ObjectMapper mapper = JsonMapperFactory.createJsonMapper();
    private final HttpClient http = HttpClient.newHttpClient();

    private ServiceRepository serviceRepo;
    private ClientRepository clientRepo;
    private ApiServer server;
    private String baseUrl;

    @BeforeEach
    void startServer() throws Exception {
        serviceRepo = new ServiceRepository();
        serviceRepo.add(new BeautyService("SRV-H01", "Classic Haircut", ServiceCategory.HAIRCUT, 45, 450.0));
        serviceRepo.add(new BeautyService("SRV-M01", "Gel Manicure", ServiceCategory.MANICURE, 60, 550.0));
        serviceRepo.add(new BeautyService("SRV-M02", "French Manicure", ServiceCategory.MANICURE, 75, 650.0));
        serviceRepo.add(new BeautyService("SRV-S01", "Aroma Massage", ServiceCategory.MASSAGE, 90, 1200.0));

        clientRepo = new ClientRepository();
        clientRepo.add(new BeautyClient("+380671112233", "Олена Мороз", LocalDate.of(1995, 3, 14)));
        clientRepo.add(new BeautyClient("+380509998877", "Анна Лисенко", LocalDate.of(2000, 11, 5)));
        clientRepo.add(new BeautyClient("+380631234567", "Катерина Ткач", LocalDate.of(1988, 7, 22)));

        server = new ApiServer(0, serviceRepo, clientRepo);
        server.start();
        baseUrl = "http://localhost:" + server.port();
    }

    @AfterEach
    void stopServer() throws Exception {
        if (server != null) {
            server.stop();
        }
    }

    // ------------------------------------------------------------------
    // 1. GET collection: 200, expected array length, UTF-8 JSON Content-Type
    // ------------------------------------------------------------------
    @Test
    @DisplayName("GET /api/services returns 200, expected array size, and application/json; charset=UTF-8")
    void getCollection_returns200AndJsonUtf8() throws Exception {
        HttpResponse<String> resp = send("GET", "/api/services", null, null);

        assertEquals(200, resp.statusCode());
        String contentType = resp.headers().firstValue("Content-Type").orElse("");
        assertTrue(contentType.toLowerCase().contains("application/json"));
        assertTrue(contentType.toLowerCase().contains("charset=utf-8"));

        List<BeautyService> items = mapper.readValue(resp.body(), new TypeReference<>() {});
        assertEquals(4, items.size());
    }

    // ------------------------------------------------------------------
    // 2. GET by identity: 200 existing, 404 ApiError absent / unknown routes
    // ------------------------------------------------------------------
    @Test
    @DisplayName("GET by identity returns 200 for existing item and 404 ApiError for absent item or unknown path")
    void getById_existingReturns200AndAbsentReturns404ApiError() throws Exception {
        HttpResponse<String> ok = send("GET", "/api/services/SRV-H01", null, null);
        assertEquals(200, ok.statusCode());
        BeautyService found = mapper.readValue(ok.body(), BeautyService.class);
        assertEquals("SRV-H01", found.getServiceCode());

        HttpResponse<String> missing = send("GET", "/api/services/SRV-999", null, null);
        assertEquals(404, missing.statusCode());
        ApiError missingErr = mapper.readValue(missing.body(), ApiError.class);
        assertEquals(404, missingErr.status());
        assertEquals("Not Found", missingErr.error());
        assertEquals("/api/services/SRV-999", missingErr.path());
        assertTrue(missingErr.violations().isEmpty());

        HttpResponse<String> extraSegment = send("GET", "/api/services/SRV-H01/extra", null, null);
        assertEquals(404, extraSegment.statusCode());
        assertEquals(404, mapper.readValue(extraSegment.body(), ApiError.class).status());

        HttpResponse<String> unknownRoute = send("GET", "/api/unknown", null, null);
        assertEquals(404, unknownRoute.statusCode());
        assertEquals("Not Found", mapper.readValue(unknownRoute.body(), ApiError.class).error());
    }

    // ------------------------------------------------------------------
    // 3. POST valid object: 201 + Location, GET Location returns same object
    // ------------------------------------------------------------------
    @Test
    @DisplayName("POST valid service returns 201 with Location header and GET at Location returns the object")
    void postValid_returns201AndLocationIsRetrievable() throws Exception {
        BeautyService payload = new BeautyService("SRV-F01", "Facial Cleansing", ServiceCategory.FACIAL, 60, 950.0);
        HttpResponse<String> postResp = send("POST", "/api/services", mapper.writeValueAsString(payload), "application/json");

        assertEquals(201, postResp.statusCode());
        String location = postResp.headers().firstValue("Location").orElseThrow();
        assertEquals("/api/services/SRV-F01", location);

        HttpResponse<String> getResp = send("GET", location, null, null);
        assertEquals(200, getResp.statusCode());
        BeautyService fetched = mapper.readValue(getResp.body(), BeautyService.class);
        assertEquals(payload, fetched);
        assertEquals("Facial Cleansing", fetched.getName());
    }

    // ------------------------------------------------------------------
    // 4. POST invalid object: 400 with all violations including custom @ValidServicePricing
    // ------------------------------------------------------------------
    @Test
    @DisplayName("POST invalid service returns 400 with all violations including custom @ValidServicePricing")
    void postInvalid_returns400WithAllViolationsAndLeavesRepoUnchanged() throws Exception {
        int sizeBefore = serviceRepo.size();
        // Violates @Pattern on serviceCode, @Size on name, AND cross-field @ValidServicePricing (120 min, 100 UAH)
        String invalidJson = """
                {
                  "serviceCode": "BAD-CODE",
                  "name": "A",
                  "category": "FACIAL",
                  "durationMinutes": 120,
                  "price": 100.0
                }
                """;
        HttpResponse<String> resp = send("POST", "/api/services", invalidJson, "application/json");

        assertEquals(400, resp.statusCode());
        assertEquals(sizeBefore, serviceRepo.size(), "Invalid entity must never be added to repository");

        ApiError error = mapper.readValue(resp.body(), ApiError.class);
        assertEquals(400, error.status());
        assertEquals("Bad Request", error.error());
        assertEquals(3, error.violations().size());
        assertTrue(error.violations().stream().anyMatch(v -> v.message().contains("Ціна послуги занадто низька")),
                "Violations must include custom cross-field @ValidServicePricing failure");
    }

    // ------------------------------------------------------------------
    // 5. POST duplicate: 409 Conflict, repo size unchanged
    // ------------------------------------------------------------------
    @Test
    @DisplayName("POST duplicate service returns 409 Conflict without changing repository size")
    void postDuplicate_returns409AndRepoUnchanged() throws Exception {
        int sizeBefore = serviceRepo.size();
        BeautyService duplicate = new BeautyService("SRV-H01", "Duplicate Haircut", ServiceCategory.HAIRCUT, 45, 500.0);

        HttpResponse<String> resp = send("POST", "/api/services", mapper.writeValueAsString(duplicate), "application/json");

        assertEquals(409, resp.statusCode());
        assertEquals(sizeBefore, serviceRepo.size());
        ApiError error = mapper.readValue(resp.body(), ApiError.class);
        assertEquals("Conflict", error.error());
    }

    // ------------------------------------------------------------------
    // 6. POST broken JSON / wrong JSON shape: 400, not 500
    // ------------------------------------------------------------------
    @Test
    @DisplayName("POST syntactically broken JSON or wrong JSON type returns 400 instead of 500")
    void postBrokenJson_returns400Not500() throws Exception {
        HttpResponse<String> broken = send("POST", "/api/services", "{ \"serviceCode\": \"SRV-X1\", ", "application/json");
        assertEquals(400, broken.statusCode());
        assertEquals("Bad Request", mapper.readValue(broken.body(), ApiError.class).error());

        HttpResponse<String> arrayInsteadOfObject = send("POST", "/api/services", "[1, 2, 3]", "application/json");
        assertEquals(400, arrayInsteadOfObject.statusCode());

        String unknownFieldJson = """
                {
                  "serviceCode": "SRV-U01",
                  "name": "Haircut",
                  "category": "HAIRCUT",
                  "durationMinutes": 45,
                  "price": 450.0,
                  "unknownField": true
                }
                """;
        HttpResponse<String> unknownField = send("POST", "/api/services", unknownFieldJson, "application/json");
        assertEquals(400, unknownField.statusCode());
    }

    // ------------------------------------------------------------------
    // 7. POST with Content-Type: text/plain -> 415 Unsupported Media Type
    // ------------------------------------------------------------------
    @Test
    @DisplayName("POST with Content-Type text/plain returns 415 Unsupported Media Type")
    void postWrongContentType_returns415() throws Exception {
        HttpResponse<String> resp = send("POST", "/api/services", "plain text body", "text/plain");

        assertEquals(415, resp.statusCode());
        ApiError error = mapper.readValue(resp.body(), ApiError.class);
        assertEquals(415, error.status());
        assertEquals("Unsupported Media Type", error.error());
    }

    // ------------------------------------------------------------------
    // 8. PUT: existing -> 200 + updated in GET; absent -> 404; mismatched id -> 400
    // ------------------------------------------------------------------
    @Test
    @DisplayName("PUT updates existing item (200), rejects absent item (404), and rejects mismatched identity (400)")
    void put_handlesSuccess404AndIdMismatch400() throws Exception {
        BeautyService updated = new BeautyService("SRV-H01", "Premium Haircut", ServiceCategory.HAIRCUT, 60, 700.0);
        HttpResponse<String> ok = send("PUT", "/api/services/SRV-H01", mapper.writeValueAsString(updated), "application/json");
        assertEquals(200, ok.statusCode());

        HttpResponse<String> afterGet = send("GET", "/api/services/SRV-H01", null, null);
        BeautyService fetched = mapper.readValue(afterGet.body(), BeautyService.class);
        assertEquals("Premium Haircut", fetched.getName());
        assertEquals(700.0, fetched.getPrice(), 0.0001);

        BeautyService absent = new BeautyService("SRV-Z99", "Missing Service", ServiceCategory.FACIAL, 60, 800.0);
        HttpResponse<String> notFound = send("PUT", "/api/services/SRV-Z99", mapper.writeValueAsString(absent), "application/json");
        assertEquals(404, notFound.statusCode());

        BeautyService mismatch = new BeautyService("SRV-M01", "Wrong Id", ServiceCategory.MANICURE, 60, 600.0);
        HttpResponse<String> badReq = send("PUT", "/api/services/SRV-H01", mapper.writeValueAsString(mismatch), "application/json");
        assertEquals(400, badReq.statusCode());
    }

    // ------------------------------------------------------------------
    // 9. DELETE: 204 with empty body, subsequent GET returns 404
    // ------------------------------------------------------------------
    @Test
    @DisplayName("DELETE existing item returns 204 with empty body and subsequent GET returns 404")
    void delete_returns204AndSubsequentGetReturns404() throws Exception {
        HttpResponse<String> del = send("DELETE", "/api/services/SRV-M01", null, null);
        assertEquals(204, del.statusCode());
        assertTrue(del.body().isEmpty());

        HttpResponse<String> afterGet = send("GET", "/api/services/SRV-M01", null, null);
        assertEquals(404, afterGet.statusCode());
    }

    // ------------------------------------------------------------------
    // 10. Unsupported HTTP method -> 405 in ApiError JSON format
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Unsupported HTTP methods return 405 Method Not Allowed in ApiError JSON format")
    void unsupportedMethod_returns405ApiError() throws Exception {
        HttpResponse<String> delCollection = send("DELETE", "/api/services", null, null);
        assertEquals(405, delCollection.statusCode());
        ApiError err1 = mapper.readValue(delCollection.body(), ApiError.class);
        assertEquals("Method Not Allowed", err1.error());

        HttpResponse<String> postItem = send("POST", "/api/services/SRV-H01", "{}", "application/json");
        assertEquals(405, postItem.statusCode());

        HttpResponse<String> patch = send("PATCH", "/api/services/SRV-H01", "{}", "application/json");
        assertEquals(405, patch.statusCode());
    }

    // ------------------------------------------------------------------
    // 11. Sorting ASC vs DESC and invalid query params -> 400
    // ------------------------------------------------------------------
    @Test
    @DisplayName("order=ASC and order=DESC return mutually reversed lists; invalid sort/order/limit return 400")
    void sortingAndInvalidParams_workCorrectly() throws Exception {
        HttpResponse<String> ascResp = send("GET", "/api/services?sort=price&order=ASC", null, null);
        HttpResponse<String> descResp = send("GET", "/api/services?sort=price&order=DESC", null, null);

        assertEquals(200, ascResp.statusCode());
        assertEquals(200, descResp.statusCode());

        List<BeautyService> asc = mapper.readValue(ascResp.body(), new TypeReference<>() {});
        List<BeautyService> desc = mapper.readValue(descResp.body(), new TypeReference<>() {});
        List<BeautyService> reversedDesc = new ArrayList<>(desc);
        Collections.reverse(reversedDesc);
        assertEquals(asc, reversedDesc);

        assertEquals(400, send("GET", "/api/services?sort=unknownField", null, null).statusCode());
        assertEquals(400, send("GET", "/api/services?order=SIDEWAYS", null, null).statusCode());
        assertEquals(400, send("GET", "/api/services?limit=-5", null, null).statusCode());
        assertEquals(400, send("GET", "/api/services?limit=abc", null, null).statusCode());
        assertEquals(400, send("GET", "/api/services?bogus=1", null, null).statusCode());
    }

    // ------------------------------------------------------------------
    // 12. Combined filtering, pagination, and stats endpoints
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Combined range filter, sorting, pagination, and stats endpoints return expected subsets")
    void filteringPaginationAndStats_returnExpectedResults() throws Exception {
        // Services with price >= 500: SRV-S01 (1200), SRV-M02 (650), SRV-M01 (550); DESC + limit=2 -> [SRV-S01, SRV-M02]
        HttpResponse<String> resp = send("GET", "/api/services?minPrice=500&sort=price&order=DESC&limit=2&offset=0", null, null);
        assertEquals(200, resp.statusCode());
        List<BeautyService> subset = mapper.readValue(resp.body(), new TypeReference<>() {});
        assertEquals(List.of("SRV-S01", "SRV-M02"),
                subset.stream().map(BeautyService::getServiceCode).toList());

        HttpResponse<String> statsResp = send("GET", "/api/services/stats", null, null);
        assertEquals(200, statsResp.statusCode());
        JsonNode stats = mapper.readTree(statsResp.body());
        assertEquals(4, stats.get("totalServices").asInt());
        assertEquals(2850.0, stats.get("totalPrice").asDouble(), 0.001);

        HttpResponse<String> clientsFiltered = send("GET", "/api/clients?bornFrom=1990-01-01&bornTo=2000-12-31&sort=birthDate&order=ASC", null, null);
        assertEquals(200, clientsFiltered.statusCode());
        List<BeautyClient> clients = mapper.readValue(clientsFiltered.body(), new TypeReference<>() {});
        assertEquals(List.of("+380671112233", "+380509998877"),
                clients.stream().map(BeautyClient::phone).toList());
    }

    // ------------------------------------------------------------------
    // 13. Ukrainian UTF-8 round-trip + special '+' identity in URL
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Client with Ukrainian text and '+380...' identity survives POST -> GET via Location unchanged")
    void ukrainianTextAndPlusIdentity_survivePostAndGetUnchanged() throws Exception {
        BeautyClient client = new BeautyClient("+380679990011", "Богдана Шевчук-Грищенко", LocalDate.of(1997, 9, 21));
        HttpResponse<String> postResp = send("POST", "/api/clients", mapper.writeValueAsString(client), "application/json; charset=UTF-8");

        assertEquals(201, postResp.statusCode());
        String location = postResp.headers().firstValue("Location").orElseThrow();
        assertEquals("/api/clients/%2B380679990011", location);

        HttpResponse<String> getResp = send("GET", location, null, null);
        assertEquals(200, getResp.statusCode());
        BeautyClient fetched = mapper.readValue(getResp.body(), BeautyClient.class);
        assertEquals(client, fetched);
        assertEquals("Богдана Шевчук-Грищенко", fetched.name());
    }

    // ------------------------------------------------------------------
    // 14. Concurrency: parallel POSTs with identical identity -> exactly one 201, rest 409
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Parallel POST requests with the same identity produce exactly one 201 and remaining 409")
    void concurrentPostSameIdentity_producesExactlyOne201AndRemaining409() throws Exception {
        int threads = 12;
        int initialSize = serviceRepo.size();
        BeautyService raceService = new BeautyService("SRV-R01", "Concurrent Spa", ServiceCategory.MASSAGE, 60, 900.0);
        String body = mapper.writeValueAsString(raceService);

        List<CompletableFuture<HttpResponse<String>>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/services"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            futures.add(http.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
        }

        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();

        List<Integer> statuses = futures.stream()
                .map(CompletableFuture::join)
                .map(HttpResponse::statusCode)
                .toList();

        long createdCount = statuses.stream().filter(s -> s == 201).count();
        long conflictCount = statuses.stream().filter(s -> s == 409).count();

        assertEquals(1, createdCount, "Exactly one concurrent POST must succeed with 201, got: " + statuses);
        assertEquals(threads - 1, conflictCount, "All other concurrent POSTs must return 409, got: " + statuses);
        assertEquals(initialSize + 1, serviceRepo.size());
    }

    // ------------------------------------------------------------------
    // Helper
    // ------------------------------------------------------------------
    private HttpResponse<String> send(String method, String path, String body, String contentType) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path));
        if (contentType != null) {
            builder.header("Content-Type", contentType);
        }
        HttpRequest.BodyPublisher publisher = (body == null)
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8);
        builder.method(method, publisher);
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }
}
