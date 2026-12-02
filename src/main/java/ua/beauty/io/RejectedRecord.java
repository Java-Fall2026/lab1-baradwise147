package ua.beauty.io;

import java.util.List;

/**
 * Details of a single rejected record (or unreadable file when {@code recordNumber == 0})
 * produced during {@link DataLoader} processing.
 *
 * @param recordNumber 1-based position in the source file, or {@code 0} for file-level errors
 * @param errors       all violation or rejection messages collected for this record
 */
public record RejectedRecord(int recordNumber, List<String> errors) {

    public RejectedRecord {
        errors = (errors == null) ? List.of() : List.copyOf(errors);
    }

    /**
     * Formats this rejected record as a single readable line listing all collected errors.
     *
     * @return single-line description
     */
    public String formatLine() {
        String prefix = (recordNumber > 0) ? ("#" + recordNumber) : "[file]";
        return prefix + " -> " + String.join("; ", errors);
    }
}
