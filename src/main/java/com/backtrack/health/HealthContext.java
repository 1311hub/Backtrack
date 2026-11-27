package com.backtrack.health;

import com.backtrack.diff.FileDiff;
import com.backtrack.model.Snapshot;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Immutable input context provided to each HealthRule during commit evaluation.
 */
public final class HealthContext {
    private final String commitMessage;
    private final Snapshot previousSnapshot;
    private final Snapshot currentSnapshot;
    private final List<FileDiff> diffs;

    public HealthContext(
            String commitMessage,
            Snapshot previousSnapshot,
            Snapshot currentSnapshot,
            List<FileDiff> diffs) {
        this.commitMessage = commitMessage == null ? "" : commitMessage;
        this.previousSnapshot = previousSnapshot == null ? Snapshot.empty() : previousSnapshot;
        this.currentSnapshot = Objects.requireNonNull(currentSnapshot, "currentSnapshot must not be null");
        this.diffs = diffs == null ? Collections.emptyList() : Collections.unmodifiableList(diffs);
    }

    public String getCommitMessage() {
        return commitMessage;
    }

    public Snapshot getPreviousSnapshot() {
        return previousSnapshot;
    }

    public Snapshot getCurrentSnapshot() {
        return currentSnapshot;
    }

    public List<FileDiff> getDiffs() {
        return diffs;
    }
}
