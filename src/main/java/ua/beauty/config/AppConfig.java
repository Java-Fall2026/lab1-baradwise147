package ua.beauty.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Properties;

/**
 * Application configuration backed by {@link Properties} loaded from {@code app.properties}.
 * Throws descriptive exceptions containing the missing key name whenever a required property is absent.
 */
public class AppConfig {

    private static final String DEFAULT_RESOURCE = "app.properties";

    private final Properties properties;

    /**
     * Creates a configuration instance wrapping an existing {@link Properties} object.
     *
     * @param properties properties source; must not be null
     */
    public AppConfig(Properties properties) {
        this.properties = Objects.requireNonNull(properties, "Properties must not be null");
    }

    /**
     * Loads configuration from {@code app.properties} on the classpath.
     *
     * @return loaded {@link AppConfig} instance
     * @throws IllegalStateException if the resource cannot be found or read
     */
    public static AppConfig loadDefault() {
        return loadFromResource(DEFAULT_RESOURCE);
    }

    /**
     * Loads configuration from the specified classpath resource.
     *
     * @param resourceName classpath resource name
     * @return loaded {@link AppConfig} instance
     * @throws IllegalStateException if the resource is missing or unreadable
     */
    public static AppConfig loadFromResource(String resourceName) {
        Properties props = new Properties();
        try (InputStream stream = AppConfig.class.getClassLoader().getResourceAsStream(resourceName)) {
            if (stream == null) {
                throw new IllegalStateException("Configuration resource not found on classpath: " + resourceName);
            }
            props.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            return new AppConfig(props);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read configuration resource: " + resourceName, e);
        }
    }

    /**
     * Returns the string value for a required configuration key.
     *
     * @param key property name
     * @return trimmed non-blank property value
     * @throws IllegalStateException if the key is missing or blank
     */
    public String getRequired(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Property key must not be null or blank");
        }
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing required configuration key: '" + key + "'");
        }
        return value.trim();
    }

    /**
     * Returns a {@link Path} parsed from a required configuration key.
     *
     * @param key property name
     * @return resolved {@link Path}
     * @throws IllegalStateException if the key is missing or blank
     */
    public Path getRequiredPath(String key) {
        return Path.of(getRequired(key));
    }

    /**
     * Returns an integer parsed from a required configuration key.
     *
     * @param key property name
     * @return parsed integer value
     * @throws IllegalStateException if the key is missing, blank, or not a valid integer
     */
    public int getRequiredInt(String key) {
        String raw = getRequired(key);
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            throw new IllegalStateException(
                    "Invalid integer value for configuration key '" + key + "': " + raw, e);
        }
    }
}
