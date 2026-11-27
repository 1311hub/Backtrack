package com.backtrack.health;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Immutable evaluation report produced by {@link CommitHealthMeter}.
 */
public final class HealthReport {
    private final int score;
    private final HealthRating rating;
    private final List<HealthWarning> warnings;

    public HealthReport(int score, List<HealthWarning> warnings) {
        this.score = Math.max(0, Math.min(100, score));
        this.rating = HealthRating.fromScore(this.score);
        this.warnings = Collections.unmodifiableList(
                Objects.requireNonNull(warnings, "warnings must not be null"));
    }

    public int getScore() {
        return score;
    }

    public HealthRating getRating() {
        return rating;
    }

    public List<HealthWarning> getWarnings() {
        return warnings;
    }

    public boolean isHealthy() {
        return warnings.isEmpty();
    }

    public String formatSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append("Commit Health Score: ").append(score).append("/100 (")
          .append(rating.getLabel()).append(")");
        if (warnings.isEmpty()) {
            sb.append(" — No issues detected.");
        } else {
            sb.append('\n');
            for (HealthWarning warning : warnings) {
                sb.append("  • ").append(warning).append('\n');
            }
        }
        return sb.toString();
    }
}
