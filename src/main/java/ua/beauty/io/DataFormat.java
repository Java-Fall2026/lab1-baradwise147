package ua.beauty.io;

import java.nio.file.Path;
import java.util.Locale;

/**
 * Supported serialization formats determined by file extension.
 */
public enum DataFormat {
    JSON,
    YAML;

    /**
     * Resolves the {@link DataFormat} from the extension of the given file path.
     *
     * @param file path to a data file
     * @return matching {@link DataFormat}
     * @throws IllegalArgumentException if {@code file} is null or has an unsupported extension
     */
    public static DataFormat fromPath(Path file) {
        if (file == null || file.getFileName() == null) {
            throw new IllegalArgumentException("File path must not be null");
        }
        String fileName = file.getFileName().toString().toLowerCase(Locale.ROOT);
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == fileName.length() - 1) {
            throw new IllegalArgumentException("File has no extension: " + file);
        }
        String extension = fileName.substring(dotIndex + 1);
        return switch (extension) {
            case "json" -> JSON;
            case "yaml", "yml" -> YAML;
            default -> throw new IllegalArgumentException(
                    "Unsupported file format '." + extension + "' for file: " + file);
        };
    }
}
