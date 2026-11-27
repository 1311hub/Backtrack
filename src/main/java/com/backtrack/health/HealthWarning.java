package com.backtrack.health;

import java.util.Objects;
import java.util.Optional;

/**
 * Immutable warning generated when a HealthRule detects a risky commit practice.
 */
public final class HealthWarning {
    private final String ruleName;
    private final String filePath;
    private final int lineNumber;
    private final String message;
    private final int penalty;

    public HealthWarning(String ruleName, String filePath, int lineNumber, String message, int penalty) {
        this.ruleName = Objects.requireNonNull(ruleName, "ruleName must not be null");
        this.filePath = filePath;
        this.lineNumber = lineNumber;
        this.message = Objects.requireNonNull(message, "message must not be null");
        this.penalty = Math.max(0, penalty);
    }

    public HealthWarning(String ruleName, String message, int penalty) {
        this(ruleName, null, -1, message, penalty);
    }

    public String getRuleName() {
        return ruleName;
    }

    public Optional<String> getFilePath() {
        return Optional.ofNullable(filePath);
    }

    public int getLineNumber() {
        return lineNumber;
    }

    public String getMessage() {
        return message;
    }

    public int getPenalty() {
        return penalty;
    }

    @Override
    public String toString() {
        String location = "";
        if (filePath != null) {
            location = lineNumber > 0 ? " [" + filePath + ":" + lineNumber + "]" : " [" + filePath + "]";
        }
        return "[-" + penalty + "] " + ruleName + location + ": " + message;
    }
}
