package com.backtrack.health.rules;

import com.backtrack.health.HealthContext;
import com.backtrack.health.HealthRule;
import com.backtrack.health.HealthWarning;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Flags empty, too-short, or generic commit messages such as "update", "fix", or "changes".
 */
public class VagueMessageRule implements HealthRule {
    public static final int DEFAULT_PENALTY = 15;
    public static final int DEFAULT_MIN_LENGTH = 5;

    private static final Set<String> GENERIC_MESSAGES = Set.of(
            "update", "updates", "updated",
            "fix", "fixes", "fixed", "bugfix",
            "change", "changes", "changed",
            "wip", "test", "testing", "misc",
            "commit", "initial", "temp", "tmp",
            "stuff", "done", "save", "minor", "edit"
    );

    private final int penalty;
    private final int minLength;

    public VagueMessageRule() {
        this(DEFAULT_PENALTY, DEFAULT_MIN_LENGTH);
    }

    public VagueMessageRule(int penalty, int minLength) {
        this.penalty = penalty;
        this.minLength = minLength;
    }

    @Override
    public String getName() {
        return "Vague Commit Message";
    }

    @Override
    public String getDescription() {
        return "Detects empty, overly short, or generic commit messages.";
    }

    @Override
    public List<HealthWarning> evaluate(HealthContext context) {
        String raw = context.getCommitMessage() == null ? "" : context.getCommitMessage().trim();
        if (raw.isEmpty()) {
            return List.of(new HealthWarning(
                    getName(),
                    "Commit message is empty. Describe what changed and why.",
                    penalty));
        }

        String normalized = raw.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s]", "")
                .trim();

        if (GENERIC_MESSAGES.contains(normalized)) {
            return List.of(new HealthWarning(
                    getName(),
                    "Commit message '" + raw + "' is too generic. Explain the specific change.",
                    penalty));
        }

        if (raw.length() < minLength) {
            return List.of(new HealthWarning(
                    getName(),
                    "Commit message '" + raw + "' is too short (fewer than " + minLength + " characters).",
                    penalty));
        }

        return List.of();
    }
}
