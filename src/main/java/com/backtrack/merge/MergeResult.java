package com.backtrack.merge;

import com.backtrack.model.Snapshot;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Result of a three-way branch merge, holding the merged file snapshot and any detected conflicts.
 */
public final class MergeResult {
    private final String targetBranch;
    private final String sourceBranch;
    private final String commonAncestorCommitId;
    private final Snapshot mergedSnapshot;
    private final List<MergeConflict> conflicts;
    private final boolean alreadyUpToDate;

    public MergeResult(
            String targetBranch,
            String sourceBranch,
            String commonAncestorCommitId,
            Snapshot mergedSnapshot,
            List<MergeConflict> conflicts,
            boolean alreadyUpToDate) {
        this.targetBranch = Objects.requireNonNull(targetBranch, "targetBranch must not be null");
        this.sourceBranch = Objects.requireNonNull(sourceBranch, "sourceBranch must not be null");
        this.commonAncestorCommitId = commonAncestorCommitId;
        this.mergedSnapshot = Objects.requireNonNull(mergedSnapshot, "mergedSnapshot must not be null");
        this.conflicts = Collections.unmodifiableList(
                Objects.requireNonNull(conflicts, "conflicts must not be null"));
        this.alreadyUpToDate = alreadyUpToDate;
    }

    public String getTargetBranch() {
        return targetBranch;
    }

    public String getSourceBranch() {
        return sourceBranch;
    }

    public String getCommonAncestorCommitId() {
        return commonAncestorCommitId;
    }

    public Snapshot getMergedSnapshot() {
        return mergedSnapshot;
    }

    public List<MergeConflict> getConflicts() {
        return conflicts;
    }

    public boolean hasConflicts() {
        return !conflicts.isEmpty();
    }

    public boolean isAlreadyUpToDate() {
        return alreadyUpToDate;
    }

    public String formatSummary() {
        if (alreadyUpToDate) {
            return "Branch '" + targetBranch + "' is already up to date with '" + sourceBranch + "'.";
        }
        if (hasConflicts()) {
            StringBuilder sb = new StringBuilder();
            sb.append("Merge of '").append(sourceBranch).append("' into '").append(targetBranch)
              .append("' produced ").append(conflicts.size()).append(" conflict(s):\n");
            for (MergeConflict conflict : conflicts) {
                sb.append("  - ").append(conflict).append('\n');
            }
            sb.append("Resolve the conflict markers (<<<<<<< / ======= / >>>>>>>) and commit.");
            return sb.toString();
        }
        return "Merged '" + sourceBranch + "' into '" + targetBranch + "' cleanly ("
                + mergedSnapshot.size() + " tracked file(s)).";
    }
}
