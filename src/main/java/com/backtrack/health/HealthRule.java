package com.backtrack.health;

import java.util.List;

/**
 * Strategy contract for commit safety checks evaluated by {@link CommitHealthMeter}.
 * New rules can be added by implementing this interface without modifying the meter.
 */
public interface HealthRule {

    String getName();

    String getDescription();

    /**
     * Inspects the candidate commit context and returns any triggered warnings.
     */
    List<HealthWarning> evaluate(HealthContext context);
}
