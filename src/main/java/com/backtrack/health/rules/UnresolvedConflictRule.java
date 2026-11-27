package com.backtrack.health.rules;

import com.backtrack.health.HealthContext;
import com.backtrack.health.HealthRule;
import com.backtrack.health.HealthWarning;
import com.backtrack.model.FileVersion;

import java.util.ArrayList;
import java.util.List;

/**
 * Detects leftover three-way merge conflict markers (<<<<<<<, =======, >>>>>>>) in tracked files.
 */
public class UnresolvedConflictRule implements HealthRule {
    public static final int DEFAULT_PENALTY = 40;

    private final int penalty;

    public UnresolvedConflictRule() {
        this(DEFAULT_PENALTY);
    }

    public UnresolvedConflictRule(int penalty) {
        this.penalty = penalty;
    }

    @Override
    public String getName() {
        return "Unresolved Merge Conflicts";
    }

    @Override
    public String getDescription() {
        return "Detects leftover conflict markers from an unresolved merge.";
    }

    @Override
    public List<HealthWarning> evaluate(HealthContext context) {
        List<String> conflictedLocations = new ArrayList<>();
        String firstFile = null;
        int firstLine = -1;

        for (FileVersion file : context.getCurrentSnapshot().getFiles().values()) {
            List<String> lines = file.getLines();
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                if (line.startsWith("<<<<<<<") || line.equals("=======") || line.startsWith(">>>>>>>")) {
                    if (firstFile == null) {
                        firstFile = file.getRelativePath();
                        firstLine = i + 1;
                    }
                    conflictedLocations.add(file.getRelativePath() + ":" + (i + 1));
                    break;
                }
            }
        }

        if (conflictedLocations.isEmpty()) {
            return List.of();
        }

        return List.of(new HealthWarning(
                getName(),
                firstFile,
                firstLine,
                "Unresolved merge conflict markers found in: " + String.join(", ", conflictedLocations),
                penalty));
    }
}
