package ua.beauty.io;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/**
 * Centralized factory for configuring Jackson {@link ObjectMapper} instances
 * shared between {@link FileStorage} and REST API {@code JsonSupport}.
 * Ensures identical ISO-8601 date formatting and strict unknown-property handling across files and HTTP.
 */
public final class JsonMapperFactory {

    private JsonMapperFactory() {
    }

    /**
     * Creates a configured JSON {@link ObjectMapper}.
     *
     * @return configured JSON mapper
     */
    public static ObjectMapper createJsonMapper() {
        return configure(new ObjectMapper());
    }

    /**
     * Creates a configured YAML {@link ObjectMapper}.
     *
     * @return configured YAML mapper
     */
    public static ObjectMapper createYamlMapper() {
        return configure(new ObjectMapper(new YAMLFactory()));
    }

    private static ObjectMapper configure(ObjectMapper mapper) {
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        mapper.enable(SerializationFeature.INDENT_OUTPUT);
        mapper.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        return mapper;
    }
}
