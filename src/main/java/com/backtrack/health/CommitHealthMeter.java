package com.backtrack.health;

import com.backtrack.health.rules.EmptyCatchBlockRule;
import com.backtrack.health.rules.LargeDiffRule;
import com.backtrack.health.rules.TodoFixmeRule;
import com.backtrack.health.rules.UnresolvedConflictRule;
import com.backtrack.health.rules.VagueMessageRule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Evaluates a candidate commit against a configurable list of {@link HealthRule} strategies.
 * Starts at 100 points, subtracts each warning's penalty, and computes a {@link HealthReport}.
 */
public class CommitHealthMeter {
    public static final int MAX_SCORE = 100;

    private final List<HealthRule> rules;

    public CommitHealthMeter() {
        this(defaultRules());
    }

    public CommitHealthMeter(List<HealthRule> rules) {
        this.rules = new ArrayList<>(Objects.requireNonNull(rules, "rules must not be null"));
    }

    public static List<HealthRule> defaultRules() {
        return List.of(
                new VagueMessageRule(),
                new TodoFixmeRule(),
                new EmptyCatchBlockRule(),
                new LargeDiffRule(),
                new UnresolvedConflictRule()
        );
    }

    public void addRule(HealthRule rule) {
        rules.add(Objects.requireNonNull(rule, "rule must not be null"));
    }

    public List<HealthRule> getRules() {
        return Collections.unmodifiableList(rules);
    }

    public HealthReport evaluate(HealthContext context) {
        Objects.requireNonNull(context, "context must not be null");
        int score = MAX_SCORE;
        List<HealthWarning> allWarnings = new ArrayList<>();

        for (HealthRule rule : rules) {
            List<HealthWarning> ruleWarnings = rule.evaluate(context);
            if (ruleWarnings != null) {
                for (HealthWarning warning : ruleWarnings) {
                    allWarnings.add(warning);
                    score -= warning.getPenalty();
                }
            }
        }
        return new HealthReport(score, allWarnings);
    }
}
