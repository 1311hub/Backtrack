package com.backtrack.health.rules;

import com.backtrack.diff.FileDiff;
import com.backtrack.health.HealthContext;
import com.backtrack.health.HealthRule;
import com.backtrack.health.HealthWarning;

import java.util.List;

/**
 * Flags commits that change a very large number of lines in a single commit.
 */
public class LargeDiffRule implements HealthRule {
    public static final int DEFAULT_MEDIUM_THRESHOLD = 100;
    public static final int DEFAULT_HIGH_THRESHOLD = 250;
    public static final int DEFAULT_MEDIUM_PENALTY = 10;
    public static final int DEFAULT_HIGH_PENALTY = 20;

    private final int mediumThreshold;
    private final int highThreshold;
    private final int mediumPenalty;
    private final int highPenalty;

    public LargeDiffRule() {
        this(DEFAULT_MEDIUM_THRESHOLD, DEFAULT_HIGH_THRESHOLD, DEFAULT_MEDIUM_PENALTY, DEFAULT_HIGH_PENALTY);
    }

    public LargeDiffRule(int mediumThreshold, int highThreshold, int mediumPenalty, int highPenalty) {
        this.mediumThreshold = mediumThreshold;
        this.highThreshold = highThreshold;
        this.mediumPenalty = mediumPenalty;
        this.highPenalty = highPenalty;
    }

    @Override
    public String getName() {
        return "Large Diff";
    }

    @Override
    public String getDescription() {
        return "Warns when a single commit changes too many lines at once.";
    }

    @Override
    public List<HealthWarning> evaluate(HealthContext context) {
        int changedLines = 0;
        for (FileDiff diff : context.getDiffs()) {
            changedLines += diff.getChangedLineCount();
        }

        if (changedLines >= highThreshold) {
            return List.of(new HealthWarning(
                    getName(),
                    "Commit modifies " + changedLines + " lines (>= " + highThreshold
                            + "). Consider splitting into smaller, focused commits.",
                    highPenalty));
        }

        if (changedLines >= mediumThreshold) {
            return List.of(new HealthWarning(
                    getName(),
                    "Commit modifies " + changedLines + " lines (>= " + mediumThreshold
                            + "). Smaller commits are easier to review and rollback.",
                    mediumPenalty));
        }

        return List.of();
    }
}
