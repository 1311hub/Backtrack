package com.backtrack.merge;

import java.util.Objects;

/**
 * Describes a merge conflict detected when both branches make incompatible changes.
 */
public final class MergeConflict {
    private final String filePath;
    private final String reason;
    private final String mergedContentWithMarkers;

    public MergeConflict(String filePath, String reason, String mergedContentWithMarkers) {
        this.filePath = Objects.requireNonNull(filePath, "filePath must not be null");
        this.reason = Objects.requireNonNull(reason, "reason must not be null");
        this.mergedContentWithMarkers = Objects.requireNonNull(
                mergedContentWithMarkers, "mergedContentWithMarkers must not be null");
    }

    public String getFilePath() {
        return filePath;
    }

    public String getReason() {
        return reason;
    }

    public String getMergedContentWithMarkers() {
        return mergedContentWithMarkers;
    }

    @Override
    public String toString() {
        return filePath + ": " + reason;
    }
}
