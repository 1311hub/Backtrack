package com.backtrack.diff;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Line-by-line comparison result for a single file between two snapshots or versions.
 */
public final class FileDiff {

    public enum Status {
        ADDED,
        MODIFIED,
        DELETED,
        UNCHANGED
    }

    private final String filePath;
    private final Status status;
    private final List<DiffLine> lines;
    private final int addedCount;
    private final int removedCount;

    public FileDiff(String filePath, Status status, List<DiffLine> lines) {
        this.filePath = Objects.requireNonNull(filePath, "filePath must not be null");
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.lines = Collections.unmodifiableList(Objects.requireNonNull(lines, "lines must not be null"));
        int added = 0;
        int removed = 0;
        for (DiffLine line : this.lines) {
            if (line.getType() == DiffLine.Type.ADDED) {
                added++;
            } else if (line.getType() == DiffLine.Type.REMOVED) {
                removed++;
            }
        }
        this.addedCount = added;
        this.removedCount = removed;
    }

    public String getFilePath() {
        return filePath;
    }

    public Status getStatus() {
        return status;
    }

    public List<DiffLine> getLines() {
        return lines;
    }

    public int getAddedCount() {
        return addedCount;
    }

    public int getRemovedCount() {
        return removedCount;
    }

    public int getChangedLineCount() {
        return addedCount + removedCount;
    }

    public boolean hasChanges() {
        return status != Status.UNCHANGED && (addedCount > 0 || removedCount > 0);
    }

    public String formatUnified() {
        StringBuilder sb = new StringBuilder();
        sb.append("=== ").append(filePath).append(" [").append(status)
          .append(" | +").append(addedCount).append(" -").append(removedCount).append("] ===\n");
        for (DiffLine line : lines) {
            sb.append(line.formatLine()).append('\n');
        }
        return sb.toString();
    }
}
