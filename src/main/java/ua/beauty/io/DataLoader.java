package ua.beauty.io;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.beauty.exception.DuplicateIdentityException;
import ua.beauty.repository.GenericRepository;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Loads entities from JSON or YAML files via {@link FileStorage}, validates every record
 * with Jakarta Bean Validation, stores valid unique entries in a {@link GenericRepository},
 * and collects all rejected records in a {@link LoadResult} without aborting on bad entries or files.
 */
public class DataLoader implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(DataLoader.class);

    private final ValidatorFactory ownedFactory;
    private final Validator validator;

    /**
     * Creates a {@code DataLoader} backed by the default Jakarta {@link ValidatorFactory}.
     */
    public DataLoader() {
        this.ownedFactory = Validation.buildDefaultValidatorFactory();
        this.validator = ownedFactory.getValidator();
    }

    /**
     * Creates a {@code DataLoader} using an externally managed {@link Validator}.
     *
     * @param validator Jakarta Bean Validation validator; must not be null
     */
    public DataLoader(Validator validator) {
        this.ownedFactory = null;
        this.validator = Objects.requireNonNull(validator, "Validator must not be null");
    }

    /**
     * Loads, validates, and inserts items from {@code file} into {@code repository}.
     * Invalid records, duplicates, and unreadable/broken files are recorded in {@link LoadResult}
     * and never terminate the loading workflow.
     *
     * @param file       path to a JSON or YAML file
     * @param type       entity class
     * @param repository target repository
     * @param <T>        entity type
     * @return {@link LoadResult} summarizing read, added, and rejected entries
     */
    public <T> LoadResult load(Path file, Class<T> type, GenericRepository<T> repository) {
        Objects.requireNonNull(type, "Entity type must not be null");
        Objects.requireNonNull(repository, "Repository must not be null");

        FileStorage<T> storage = new FileStorage<>(type);
        List<T> items;
        try {
            items = storage.load(file);
        } catch (IOException | IllegalArgumentException e) {
            String message = "file: failed to read '" + file + "' (" + e.getMessage() + ")";
            log.error("Failed to load file '{}': {}", file, e.getMessage());
            RejectedRecord fileFailure = new RejectedRecord(0, List.of(message));
            log.info("Summary for '{}': read=0, added=0, rejected=1", file);
            return new LoadResult(0, 0, List.of(fileFailure));
        }

        int totalRead = items.size();
        int added = 0;
        List<RejectedRecord> rejected = new ArrayList<>();

        for (int i = 0; i < totalRead; i++) {
            int recordNumber = i + 1;
            T item = items.get(i);

            if (item == null) {
                RejectedRecord rec = new RejectedRecord(recordNumber, List.of("record: entry is null"));
                rejected.add(rec);
                log.warn("Rejected record {} in '{}': {}", recordNumber, file, rec.formatLine());
                continue;
            }

            Set<ConstraintViolation<T>> violations = validator.validate(item);
            if (!violations.isEmpty()) {
                List<String> errors = violations.stream()
                        .sorted(Comparator.comparing((ConstraintViolation<T> v) -> v.getPropertyPath().toString())
                                .thenComparing(ConstraintViolation::getMessage))
                        .map(this::formatViolation)
                        .toList();
                RejectedRecord rec = new RejectedRecord(recordNumber, errors);
                rejected.add(rec);
                log.warn("Rejected invalid record {} in '{}': {}", recordNumber, file, rec.formatLine());
                continue;
            }

            try {
                repository.add(item);
                added++;
            } catch (DuplicateIdentityException | IllegalArgumentException e) {
                RejectedRecord rec = new RejectedRecord(recordNumber, List.of("identity: " + e.getMessage()));
                rejected.add(rec);
                log.warn("Rejected duplicate/invalid-key record {} in '{}': {}",
                        recordNumber, file, rec.formatLine());
            }
        }

        log.info("Loaded '{}': read={}, added={}, rejected={}", file, totalRead, added, rejected.size());
        return new LoadResult(totalRead, added, rejected);
    }

    private <T> String formatViolation(ConstraintViolation<T> violation) {
        String path = violation.getPropertyPath().toString();
        String field = path.isBlank() ? "object" : path;
        return field + ": " + violation.getMessage();
    }

    @Override
    public void close() {
        if (ownedFactory != null) {
            ownedFactory.close();
        }
    }
}
