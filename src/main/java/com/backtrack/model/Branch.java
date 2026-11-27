package com.backtrack.model;

import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Encapsulates a named branch pointing to the latest commit in a chain of commits.
 * Uses LinkedList to preserve chronological commit chain order on the branch.
 */
public class Branch {
    private final String name;
    private String headCommitId;
    private final LinkedList<String> commitIds;

    public Branch(String name) {
        this(name, null, new LinkedList<>());
    }

    public Branch(String name, String headCommitId, List<String> commitIds) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Branch name must not be blank");
        }
        this.name = name.trim();
        this.headCommitId = headCommitId;
        this.commitIds = new LinkedList<>();
        if (commitIds != null) {
            this.commitIds.addAll(commitIds);
        }
    }

    public String getName() {
        return name;
    }

    public Optional<String> getHeadCommitId() {
        return Optional.ofNullable(headCommitId);
    }

    public void advanceHead(String commitId) {
        Objects.requireNonNull(commitId, "commitId must not be null");
        this.headCommitId = commitId;
        if (!this.commitIds.contains(commitId)) {
            this.commitIds.addFirst(commitId);
        }
    }

    /**
     * Resets the branch pointer to an existing commit in the history.
     */
    public void resetHead(String commitId, List<String> updatedChain) {
        this.headCommitId = commitId;
        this.commitIds.clear();
        if (updatedChain != null) {
            this.commitIds.addAll(updatedChain);
        }
    }

    /**
     * Returns commit IDs from newest (head) to oldest on this branch.
     */
    public List<String> getCommitIds() {
        return Collections.unmodifiableList(commitIds);
    }

    public int getCommitCount() {
        return commitIds.size();
    }

    @Override
    public String toString() {
        String head = headCommitId == null ? "no commits" : headCommitId.substring(0, Math.min(7, headCommitId.length()));
        return name + " -> " + head;
    }
}
