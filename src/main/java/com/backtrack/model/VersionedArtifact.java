package com.backtrack.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Abstract base representation of a versioned artifact in BACKTRACK,
 * demonstrating abstraction and content-addressable hashing.
 */
public abstract class VersionedArtifact {
    private final String contentHash;

    protected VersionedArtifact(String contentHash) {
        this.contentHash = Objects.requireNonNull(contentHash, "contentHash must not be null");
    }

    public String getContentHash() {
        return contentHash;
    }

    /**
     * Computes a lowercase hexadecimal SHA-1 digest of the given text.
     */
    public static String sha1Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] hashBytes = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hashBytes.length * 2);
            for (byte b : hashBytes) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-1 algorithm is unavailable in this JVM", e);
        }
    }

    /**
     * Returns a concise human-readable description of this versioned artifact.
     */
    public abstract String describe();
}
