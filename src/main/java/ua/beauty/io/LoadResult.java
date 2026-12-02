package ua.beauty.io;

import java.util.List;

/**
 * Immutable summary of a {@link DataLoader} operation on a single data file.
 *
 * @param totalRead total number of records deserialized from the file
 * @param added     number of valid, non-duplicate records added to the repository
 * @param rejected  list of all rejected records (validation errors, duplicates, or file-level failures)
 */
public record LoadResult(int totalRead, int added, List<RejectedRecord> rejected) {

    public LoadResult {
        rejected = (rejected == null) ? List.of() : List.copyOf(rejected);
    }

    /**
     * Returns the number of rejected records.
     *
     * @return rejected count
     */
    public int rejectedCount() {
        return rejected.size();
    }
}
