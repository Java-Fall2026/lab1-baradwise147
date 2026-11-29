package ua.beauty;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import ua.beauty.config.AppConfig;
import ua.beauty.io.DataFormat;
import ua.beauty.io.DataLoader;
import ua.beauty.io.FileStorage;
import ua.beauty.io.LoadResult;
import ua.beauty.model.BeautyClient;
import ua.beauty.model.BeautyService;
import ua.beauty.model.ServiceCategory;
import ua.beauty.repository.ClientRepository;
import ua.beauty.repository.ServiceRepository;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for Lab 6: JSON/YAML FileStorage, ISO date serialization, AppConfig,
 * standard and custom Jakarta Bean Validation annotations, and DataLoader rejection handling.
 * All temporary files are created strictly inside {@link TempDir}.
 */
@DisplayName("Lab 6 Serialization, Validation, and DataLoader Tests")
class Lab6SerializationAndValidationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void initValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        if (validatorFactory != null) {
            validatorFactory.close();
        }
    }

    // ------------------------------------------------------------------
    // 1. JSON save -> load round-trip
    // ------------------------------------------------------------------
    @Test
    @DisplayName("JSON: save then load produces an equal list of BeautyService")
    void jsonSaveThenLoad_returnsEqualList(@TempDir Path tempDir) throws IOException {
        FileStorage<BeautyService> storage = new FileStorage<>(BeautyService.class);
        Path jsonFile = tempDir.resolve("services.json");

        List<BeautyService> original = List.of(
                new BeautyService("SRV-H01", "Classic Haircut", ServiceCategory.HAIRCUT, 45, 450.0),
                new BeautyService("SRV-M01", "Gel Manicure", ServiceCategory.MANICURE, 60, 550.0)
        );

        storage.save(jsonFile, original);
        List<BeautyService> loaded = storage.load(jsonFile);

        assertEquals(original, loaded);
        assertEquals("Classic Haircut", loaded.get(0).getName());
        assertEquals(550.0, loaded.get(1).getPrice(), 0.0001);
    }

    // ------------------------------------------------------------------
    // 2. YAML save -> load round-trip (.yaml and .yml)
    // ------------------------------------------------------------------
    @Test
    @DisplayName("YAML: save then load produces an equal list of BeautyClient")
    void yamlSaveThenLoad_returnsEqualList(@TempDir Path tempDir) throws IOException {
        FileStorage<BeautyClient> storage = new FileStorage<>(BeautyClient.class);
        Path yamlFile = tempDir.resolve("clients.yaml");
        Path ymlFile = tempDir.resolve("clients_alt.yml");

        List<BeautyClient> original = List.of(
                new BeautyClient("+380671112233", "Олена Мороз", LocalDate.of(1995, 3, 14)),
                new BeautyClient("+380509998877", "Анна Лисенко", LocalDate.of(2000, 11, 5))
        );

        storage.save(yamlFile, original);
        storage.save(ymlFile, original);

        assertEquals(original, storage.load(yamlFile));
        assertEquals(original, storage.load(ymlFile));
    }

    // ------------------------------------------------------------------
    // 3. Dates written as ISO-8601 strings, not numeric arrays
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Saved JSON and YAML files serialize LocalDate as ISO-8601 strings")
    void savedFiles_serializeDatesAsIsoStrings(@TempDir Path tempDir) throws IOException {
        FileStorage<BeautyClient> storage = new FileStorage<>(BeautyClient.class);
        List<BeautyClient> clients = List.of(
                new BeautyClient("+380671112233", "Олена Мороз", LocalDate.of(1995, 3, 14))
        );

        Path jsonFile = tempDir.resolve("clients.json");
        Path yamlFile = tempDir.resolve("clients.yaml");
        storage.save(jsonFile, clients);
        storage.save(yamlFile, clients);

        String jsonContent = Files.readString(jsonFile, StandardCharsets.UTF_8);
        String yamlContent = Files.readString(yamlFile, StandardCharsets.UTF_8);

        assertTrue(jsonContent.contains("\"1995-03-14\""), "JSON must contain ISO date string");
        assertFalse(jsonContent.contains("[ 1995"), "JSON must not serialize date as array");
        assertTrue(yamlContent.contains("1995-03-14"), "YAML must contain ISO date string");
    }

    // ------------------------------------------------------------------
    // 4. Unsupported file extension throws IllegalArgumentException
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Unsupported or missing file extension throws IllegalArgumentException")
    void unsupportedExtension_throwsIllegalArgumentException(@TempDir Path tempDir) {
        FileStorage<BeautyService> storage = new FileStorage<>(BeautyService.class);
        Path xmlFile = tempDir.resolve("services.xml");
        Path noExtFile = tempDir.resolve("services");

        assertThrows(IllegalArgumentException.class, () -> DataFormat.fromPath(xmlFile));
        assertThrows(IllegalArgumentException.class, () -> DataFormat.fromPath(noExtFile));
        assertThrows(IllegalArgumentException.class, () -> storage.load(xmlFile));
        assertThrows(IllegalArgumentException.class, () -> storage.save(xmlFile, List.of()));
    }

    // ------------------------------------------------------------------
    // 5. Parameterized test for every standard Jakarta Validation annotation
    // ------------------------------------------------------------------
    @ParameterizedTest(name = "{0} -> expected violation on field ''{2}''")
    @MethodSource("invalidStandardAnnotationCases")
    @DisplayName("Each standard Jakarta Validation annotation catches invalid values on the expected field")
    void standardAnnotations_catchInvalidValues(String description, Object candidate, String expectedField) {
        Set<ConstraintViolation<Object>> violations = validator.validate(candidate);

        assertFalse(violations.isEmpty(), "Expected validation failure for: " + description);
        assertTrue(
                violations.stream().anyMatch(v -> expectedField.equals(v.getPropertyPath().toString())),
                "Expected violation on field '" + expectedField + "', got: " + violations
        );
    }

    static Stream<Arguments> invalidStandardAnnotationCases() {
        return Stream.of(
                Arguments.of("@NotBlank on BeautyService.serviceCode",
                        new BeautyService("   ", "Classic Haircut", ServiceCategory.HAIRCUT, 45, 450.0),
                        "serviceCode"),
                Arguments.of("@Pattern on BeautyService.serviceCode",
                        new BeautyService("BAD-123", "Classic Haircut", ServiceCategory.HAIRCUT, 45, 450.0),
                        "serviceCode"),
                Arguments.of("@Size on BeautyService.name",
                        new BeautyService("SRV-H01", "A", ServiceCategory.HAIRCUT, 45, 450.0),
                        "name"),
                Arguments.of("@NotNull on BeautyService.category",
                        new BeautyService("SRV-H01", "Classic Haircut", null, 45, 450.0),
                        "category"),
                Arguments.of("@Min on BeautyService.durationMinutes",
                        new BeautyService("SRV-H01", "Quick Cut", ServiceCategory.HAIRCUT, 5, 450.0),
                        "durationMinutes"),
                Arguments.of("@Max on BeautyService.durationMinutes",
                        new BeautyService("SRV-H01", "Endless Spa", ServiceCategory.MASSAGE, 300, 1500.0),
                        "durationMinutes"),
                Arguments.of("@Positive on BeautyService.price",
                        new BeautyService("SRV-H01", "Free Cut", ServiceCategory.HAIRCUT, 45, -10.0),
                        "price"),
                Arguments.of("@Pattern on BeautyClient.phone",
                        new BeautyClient("0671112233", "Олена Мороз", LocalDate.of(1995, 3, 14)),
                        "phone"),
                Arguments.of("@NotBlank on BeautyClient.name",
                        new BeautyClient("+380671112233", "   ", LocalDate.of(1995, 3, 14)),
                        "name"),
                Arguments.of("@NotNull on BeautyClient.birthDate",
                        new BeautyClient("+380671112233", "Олена Мороз", null),
                        "birthDate"),
                Arguments.of("@Past on BeautyClient.birthDate",
                        new BeautyClient("+380671112233", "Олена Мороз", LocalDate.now().plusYears(1)),
                        "birthDate")
        );
    }

    // ------------------------------------------------------------------
    // 6. Custom cross-field annotation @ValidServicePricing
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Custom @ValidServicePricing passes valid service and rejects underpriced long service")
    void customAnnotation_validPassesAndInvalidFails() {
        // 60 min * 3.0 UAH/min = 180.0 minimum -> 300.0 is valid
        BeautyService valid = new BeautyService("SRV-H01", "Standard Haircut", ServiceCategory.HAIRCUT, 60, 300.0);
        assertTrue(validator.validate(valid).isEmpty());

        // 120 min * 3.0 UAH/min = 360.0 minimum -> 150.0 passes @Min/@Max/@Positive but fails @ValidServicePricing
        BeautyService underpriced = new BeautyService("SRV-F02", "Underpriced Spa", ServiceCategory.FACIAL, 120, 150.0);
        Set<ConstraintViolation<BeautyService>> violations = validator.validate(underpriced);

        assertEquals(1, violations.size());
        assertTrue(violations.iterator().next().getMessage().contains("Ціна послуги занадто низька"));
    }

    // ------------------------------------------------------------------
    // 7. DataLoader rejects invalid records (collecting ALL violations)
    // ------------------------------------------------------------------
    @Test
    @DisplayName("DataLoader stores only valid records and records all violations for rejected entries")
    void dataLoader_filtersInvalidRecordsAndCollectsAllViolations(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("mixed_services.json");
        FileStorage<BeautyService> storage = new FileStorage<>(BeautyService.class);
        storage.save(file, List.of(
                new BeautyService("SRV-H01", "Valid Haircut", ServiceCategory.HAIRCUT, 45, 450.0),
                new BeautyService("BAD-CODE", "A", ServiceCategory.HAIRCUT, 30, 300.0), // 2 violations!
                new BeautyService("SRV-F02", "Underpriced Spa", ServiceCategory.FACIAL, 120, 100.0), // cross-field
                new BeautyService("SRV-M01", "Gel Manicure", ServiceCategory.MANICURE, 60, 550.0)
        ));

        ServiceRepository repo = new ServiceRepository();
        DataLoader loader = new DataLoader(validator);
        LoadResult result = loader.load(file, BeautyService.class, repo);

        assertEquals(4, result.totalRead());
        assertEquals(2, result.added());
        assertEquals(2, result.rejectedCount());
        assertEquals(2, repo.size());
        assertTrue(repo.findByIdentity("SRV-H01").isPresent());
        assertTrue(repo.findByIdentity("SRV-M01").isPresent());

        // Verify record #2 collected BOTH violations (serviceCode + name), not just the first
        assertEquals(2, result.rejected().get(0).recordNumber());
        assertEquals(2, result.rejected().get(0).errors().size());
    }

    // ------------------------------------------------------------------
    // 8. DataLoader captures duplicate identity as rejected without throwing
    // ------------------------------------------------------------------
    @Test
    @DisplayName("DataLoader places duplicate identity into rejected list instead of throwing")
    void dataLoader_duplicateIdentityGoesToRejected(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("clients_dup.yaml");
        FileStorage<BeautyClient> storage = new FileStorage<>(BeautyClient.class);
        storage.save(file, List.of(
                new BeautyClient("+380671112233", "Олена Мороз", LocalDate.of(1995, 3, 14)),
                new BeautyClient("+380671112233", "Олена Дублікат", LocalDate.of(1995, 3, 14))
        ));

        ClientRepository repo = new ClientRepository();
        DataLoader loader = new DataLoader(validator);
        LoadResult result = assertDoesNotThrow(() -> loader.load(file, BeautyClient.class, repo));

        assertEquals(2, result.totalRead());
        assertEquals(1, result.added());
        assertEquals(1, result.rejectedCount());
        assertEquals(1, repo.size());
        assertEquals(2, result.rejected().get(0).recordNumber());
        assertTrue(result.rejected().get(0).formatLine().contains("Duplicate identity"));
    }

    // ------------------------------------------------------------------
    // 9. Broken JSON and missing file do not crash DataLoader
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Syntactically broken JSON and missing file do not crash DataLoader")
    void dataLoader_brokenAndMissingFilesDoNotCrash(@TempDir Path tempDir) throws IOException {
        Path brokenFile = tempDir.resolve("broken.json");
        Files.writeString(brokenFile, "[ { \"serviceCode\": \"SRV-H01\", ", StandardCharsets.UTF_8);
        Path missingFile = tempDir.resolve("does_not_exist.json");

        ServiceRepository repo = new ServiceRepository();
        DataLoader loader = new DataLoader(validator);

        LoadResult brokenResult = assertDoesNotThrow(() -> loader.load(brokenFile, BeautyService.class, repo));
        LoadResult missingResult = assertDoesNotThrow(() -> loader.load(missingFile, BeautyService.class, repo));

        assertEquals(0, brokenResult.added());
        assertEquals(1, brokenResult.rejectedCount());
        assertEquals(0, missingResult.added());
        assertEquals(1, missingResult.rejectedCount());
        assertEquals(0, repo.size());
    }

    // ------------------------------------------------------------------
    // 10. Missing key in Properties throws exception naming the key
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Missing key in AppConfig throws IllegalStateException containing the key name")
    void appConfig_missingKeyThrowsExceptionWithKeyName() {
        Properties props = new Properties();
        props.setProperty("data.services.path", "data/services.json");
        AppConfig config = new AppConfig(props);

        assertEquals(Path.of("data/services.json"), config.getRequiredPath("data.services.path"));

        String missingKey = "data.unknown.path";
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> config.getRequiredPath(missingKey));
        assertTrue(ex.getMessage().contains(missingKey),
                "Exception message must mention the missing key name, got: " + ex.getMessage());
    }
}
