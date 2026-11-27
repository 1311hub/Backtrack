package com.backtrack.model;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Immutable snapshot of all tracked files at the moment of a commit.
 * Uses HashMap internally and exposes unmodifiable views for safe encapsulation.
 */
public final class Snapshot {
    private final Map<String, FileVersion> files;

    public Snapshot(Map<String, FileVersion> files) {
        Map<String, FileVersion> copy = new HashMap<>();
        if (files != null) {
            for (Map.Entry<String, FileVersion> entry : files.entrySet()) {
                String normalizedKey = FileVersion.normalizePath(entry.getKey());
                copy.put(normalizedKey, entry.getValue());
            }
        }
        this.files = Collections.unmodifiableMap(copy);
    }

    public static Snapshot empty() {
        return new Snapshot(Collections.emptyMap());
    }

    public Map<String, FileVersion> getFiles() {
        return files;
    }

    public Optional<FileVersion> getFile(String relativePath) {
        if (relativePath == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(files.get(FileVersion.normalizePath(relativePath)));
    }

    public boolean containsFile(String relativePath) {
        return relativePath != null && files.containsKey(FileVersion.normalizePath(relativePath));
    }

    public Set<String> getFilePaths() {
        return files.keySet();
    }

    public int size() {
        return files.size();
    }

    public boolean isEmpty() {
        return files.isEmpty();
    }

    /**
     * Produces a deterministic fingerprint across all files in sorted path order.
     */
    public String computeTreeHash() {
        TreeMap<String, FileVersion> sorted = new TreeMap<>(files);
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, FileVersion> entry : sorted.entrySet()) {
            sb.append(entry.getKey()).append(':').append(entry.getValue().getContentHash()).append('\n');
        }
        return VersionedArtifact.sha1Hex(sb.toString());
    }
}
