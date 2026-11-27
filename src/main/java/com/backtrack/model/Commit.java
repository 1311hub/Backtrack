package com.backtrack.model;

import com.backtrack.health.HealthReport;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable commit object storing a SHA-1 id, message, timestamp, parent pointers,
 * file snapshot, and Commit Health Meter evaluation.
 */
public final class Commit {
    private static final DateTimeFormatter DISPLAY_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private final String id;
    private final String message;
    private final Instant timestamp;
    private final String parentId;
    private final String mergeParentId;
    private final String branchName;
    private final Snapshot snapshot;
    private final HealthReport healthReport;

    public Commit(
            String message,
            Instant timestamp,
            String parentId,
            String mergeParentId,
            String branchName,
            Snapshot snapshot,
            HealthReport healthReport) {
        this.message = Objects.requireNonNull(message, "message must not be null");
        this.timestamp = Objects.requireNonNull(timestamp, "timestamp must not be null");
        this.parentId = parentId;
        this.mergeParentId = mergeParentId;
        this.branchName = Objects.requireNonNull(branchName, "branchName must not be null");
        this.snapshot = Objects.requireNonNull(snapshot, "snapshot must not be null");
        this.healthReport = Objects.requireNonNull(healthReport, "healthReport must not be null");
        this.id = computeId(parentId, mergeParentId, branchName, timestamp, message, snapshot.computeTreeHash());
    }

    /**
     * Reconstructs a persisted commit using its stored SHA-1 id.
     */
    public Commit(
            String id,
            String message,
            Instant timestamp,
            String parentId,
            String mergeParentId,
            String branchName,
            Snapshot snapshot,
            HealthReport healthReport) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.message = Objects.requireNonNull(message, "message must not be null");
        this.timestamp = Objects.requireNonNull(timestamp, "timestamp must not be null");
        this.parentId = parentId;
        this.mergeParentId = mergeParentId;
        this.branchName = Objects.requireNonNull(branchName, "branchName must not be null");
        this.snapshot = Objects.requireNonNull(snapshot, "snapshot must not be null");
        this.healthReport = Objects.requireNonNull(healthReport, "healthReport must not be null");
    }

    private static String computeId(
            String parentId,
            String mergeParentId,
            String branchName,
            Instant timestamp,
            String message,
            String treeHash) {
        String payload = (parentId == null ? "root" : parentId) + "|"
                + (mergeParentId == null ? "" : mergeParentId) + "|"
                + branchName + "|"
                + timestamp.toString() + "|"
                + message + "|"
                + treeHash;
        return VersionedArtifact.sha1Hex(payload);
    }

    public String getId() {
        return id;
    }

    public String getShortId() {
        return id.length() > 7 ? id.substring(0, 7) : id;
    }

    public String getMessage() {
        return message;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public String getFormattedTimestamp() {
        return DISPLAY_TIME.format(timestamp);
    }

    public Optional<String> getParentId() {
        return Optional.ofNullable(parentId);
    }

    public Optional<String> getMergeParentId() {
        return Optional.ofNullable(mergeParentId);
    }

    public String getBranchName() {
        return branchName;
    }

    public Snapshot getSnapshot() {
        return snapshot;
    }

    public HealthReport getHealthReport() {
        return healthReport;
    }

    public boolean isMergeCommit() {
        return mergeParentId != null && !mergeParentId.isBlank();
    }

    @Override
    public String toString() {
        return getShortId() + " [" + branchName + "] " + message
                + " (Health: " + healthReport.getScore() + "/100 " + healthReport.getRating().getLabel() + ")";
    }
}
