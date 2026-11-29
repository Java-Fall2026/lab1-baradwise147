package ua.beauty.io;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Generic file storage capable of serializing and deserializing lists of entities
 * to and from JSON and YAML files using shared {@link JsonMapperFactory} configuration.
 *
 * <p>Format is inferred from the file extension via {@link DataFormat}.
 * Java time types ({@code LocalDate}, {@code LocalDateTime}) are always written as ISO-8601 strings.</p>
 *
 * @param <T> entity type handled by this storage
 */
public class FileStorage<T> {

    private static final ObjectMapper SHARED_JSON_MAPPER = JsonMapperFactory.createJsonMapper();
    private static final ObjectMapper SHARED_YAML_MAPPER = JsonMapperFactory.createYamlMapper();

    private final Class<T> type;

    /**
     * Creates a file storage instance for the given entity class.
     *
     * @param type runtime class of stored entities; must not be null
     */
    public FileStorage(Class<T> type) {
        this.type = Objects.requireNonNull(type, "Entity type must not be null");
    }

    /**
     * Loads a list of entities from the specified JSON or YAML file.
     *
     * @param file path to the input file
     * @return list of deserialized entities (empty if file content is empty)
     * @throws IOException              if an I/O or syntax parsing error occurs
     * @throws IllegalArgumentException if the file extension is unsupported
     */
    public List<T> load(Path file) throws IOException {
        ObjectMapper mapper = mapperFor(file);
        JavaType listType = mapper.getTypeFactory().constructCollectionType(List.class, type);
        List<T> items = mapper.readValue(file.toFile(), listType);
        return (items == null) ? List.of() : items;
    }

    /**
     * Saves the given list of entities to the specified JSON or YAML file.
     *
     * @param file  path to the output file
     * @param items entities to serialize; must not be null
     * @throws IOException              if an I/O error occurs while writing
     * @throws IllegalArgumentException if {@code items} is null or file extension is unsupported
     */
    public void save(Path file, List<T> items) throws IOException {
        if (items == null) {
            throw new IllegalArgumentException("Items list to save must not be null");
        }
        ObjectMapper mapper = mapperFor(file);
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        mapper.writeValue(file.toFile(), items);
    }

    private ObjectMapper mapperFor(Path file) {
        DataFormat format = DataFormat.fromPath(file);
        return switch (format) {
            case JSON -> SHARED_JSON_MAPPER;
            case YAML -> SHARED_YAML_MAPPER;
        };
    }
}
