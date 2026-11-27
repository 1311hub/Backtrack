package com.backtrack.health.rules;

import com.backtrack.diff.DiffLine;
import com.backtrack.diff.FileDiff;
import com.backtrack.health.HealthContext;
import com.backtrack.health.HealthRule;
import com.backtrack.health.HealthWarning;
import com.backtrack.model.FileVersion;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Detects unfinished work markers (TODO / FIXME) introduced in committed code.
 * Deducts a configurable penalty per occurrence up to a configurable cap.
 */
public class TodoFixmeRule implements HealthRule {
    public static final int DEFAULT_PENALTY_EACH = 10;
    public static final int DEFAULT_MAX_PENALTY = 20;

    private static final Pattern MARKER_PATTERN = Pattern.compile("\\b(TODO|FIXME)\\b", Pattern.CASE_INSENSITIVE);

    private final int penaltyEach;
    private final int maxPenalty;

    public TodoFixmeRule() {
        this(DEFAULT_PENALTY_EACH, DEFAULT_MAX_PENALTY);
    }

    public TodoFixmeRule(int penaltyEach, int maxPenalty) {
        this.penaltyEach = penaltyEach;
        this.maxPenalty = maxPenalty;
    }

    @Override
    public String getName() {
        return "TODO / FIXME Marker";
    }

    @Override
    public String getDescription() {
        return "Detects leftover TODO or FIXME markers in newly added or modified lines.";
    }

    @Override
    public List<HealthWarning> evaluate(HealthContext context) {
        List<HealthWarning> warnings = new ArrayList<>();
        int totalDeducted = 0;

        if (!context.getDiffs().isEmpty()) {
            for (FileDiff diff : context.getDiffs()) {
                if (diff.getStatus() == FileDiff.Status.DELETED || diff.getStatus() == FileDiff.Status.UNCHANGED) {
                    continue;
                }
                for (DiffLine line : diff.getLines()) {
                    if (line.getType() == DiffLine.Type.ADDED && MARKER_PATTERN.matcher(line.getContent()).find()) {
                        int applied = Math.min(penaltyEach, maxPenalty - totalDeducted);
                        totalDeducted += applied;
                        warnings.add(new HealthWarning(
                                getName(),
                                diff.getFilePath(),
                                line.getNewLineNumber(),
                                "Unfinished marker found: " + line.getContent().trim(),
                                applied));
                        if (totalDeducted >= maxPenalty) {
                            return warnings;
                        }
                    }
                }
            }
        } else {
            for (FileVersion file : context.getCurrentSnapshot().getFiles().values()) {
                List<String> lines = file.getLines();
                for (int i = 0; i < lines.size(); i++) {
                    String content = lines.get(i);
                    if (MARKER_PATTERN.matcher(content).find()) {
                        int applied = Math.min(penaltyEach, maxPenalty - totalDeducted);
                        totalDeducted += applied;
                        warnings.add(new HealthWarning(
                                getName(),
                                file.getRelativePath(),
                                i + 1,
                                "Unfinished marker found: " + content.trim(),
                                applied));
                        if (totalDeducted >= maxPenalty) {
                            return warnings;
                        }
                    }
                }
            }
        }
        return warnings;
    }
}
