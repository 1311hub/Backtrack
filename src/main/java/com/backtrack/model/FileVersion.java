package com.backtrack.model;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Immutable representation of a tracked file's saved content at a specific point in time.
 */
public final class FileVersion extends VersionedArtifact {
    private final String relativePath;
    private final String content;
    private final List<String> lines;

    public FileVersion(String relativePath, String content) {
        super(sha1Hex(normalizeContent(content)));
        this.relativePath = normalizePath(Objects.requireNonNull(relativePath, "relativePath must not be null"));
        this.content = normalizeContent(Objects.requireNonNull(content, "content must not be null"));
        this.lines = splitLines(this.content);
    }

    public FileVersion(String relativePath, String content, String expectedHash) {
        super(Objects.requireNonNull(expectedHash, "expectedHash must not be null"));
        this.relativePath = normalizePath(Objects.requireNonNull(relativePath, "relativePath must not be null"));
        this.content = normalizeContent(Objects.requireNonNull(content, "content must not be null"));
        this.lines = splitLines(this.content);
    }

    public static String normalizePath(String path) {
        return path.replace('\\', '/').replaceAll("^\\./+", "");
    }

    public static String normalizeContent(String raw) {
        return raw.replace("\r\n", "\n").replace("\r", "\n");
    }

    public static List<String> splitLines(String normalizedContent) {
        if (normalizedContent.isEmpty()) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(Arrays.asList(normalizedContent.split("\n", -1)));
    }

    public String getRelativePath() {
        return relativePath;
    }

    public String getContent() {
        return content;
    }

    public List<String> getLines() {
        return lines;
    }

    public int getLineCount() {
        return lines.size();
    }

    public int getByteSize() {
        return content.getBytes(StandardCharsets.UTF_8).length;
    }

    @Override
    public String describe() {
        return relativePath + " (" + lines.size() + " lines, " + getContentHash().substring(0, 7) + ")";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof FileVersion other)) return false;
        return relativePath.equals(other.relativePath)
                && getContentHash().equals(other.getContentHash())
                && content.equals(other.content);
    }

    @Override
    public int hashCode() {
        return Objects.hash(relativePath, getContentHash());
    }
}
