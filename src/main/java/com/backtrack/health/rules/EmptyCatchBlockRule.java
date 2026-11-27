package com.backtrack.health.rules;

import com.backtrack.diff.FileDiff;
import com.backtrack.health.HealthContext;
import com.backtrack.health.HealthRule;
import com.backtrack.health.HealthWarning;
import com.backtrack.model.FileVersion;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Detects empty catch blocks that silently swallow exceptions.
 * Handles single-line and multi-line catch blocks, including comment-only bodies.
 */
public class EmptyCatchBlockRule implements HealthRule {
    public static final int DEFAULT_PENALTY_EACH = 15;
    public static final int DEFAULT_MAX_PENALTY = 30;

    private static final Pattern EMPTY_CATCH_PATTERN = Pattern.compile(
            "\\bcatch\\s*\\([^)]*\\)\\s*\\{(?:\\s|//[^\\n]*|/\\*[\\s\\S]*?\\*/)*\\}");

    private final int penaltyEach;
    private final int maxPenalty;

    public EmptyCatchBlockRule() {
        this(DEFAULT_PENALTY_EACH, DEFAULT_MAX_PENALTY);
    }

    public EmptyCatchBlockRule(int penaltyEach, int maxPenalty) {
        this.penaltyEach = penaltyEach;
        this.maxPenalty = maxPenalty;
    }

    @Override
    public String getName() {
        return "Empty Catch Block";
    }

    @Override
    public String getDescription() {
        return "Detects catch blocks that silently ignore exceptions.";
    }

    @Override
    public List<HealthWarning> evaluate(HealthContext context) {
        Set<String> targetPaths = new HashSet<>();
        if (!context.getDiffs().isEmpty()) {
            for (FileDiff diff : context.getDiffs()) {
                if (diff.getStatus() == FileDiff.Status.ADDED || diff.getStatus() == FileDiff.Status.MODIFIED) {
                    targetPaths.add(diff.getFilePath());
                }
            }
        } else {
            targetPaths.addAll(context.getCurrentSnapshot().getFilePaths());
        }

        List<HealthWarning> warnings = new ArrayList<>();
        int totalDeducted = 0;

        for (String path : targetPaths) {
            FileVersion file = context.getCurrentSnapshot().getFile(path).orElse(null);
            if (file == null) {
                continue;
            }
            String content = file.getContent();
            Matcher matcher = EMPTY_CATCH_PATTERN.matcher(content);
            while (matcher.find()) {
                int lineNumber = countLineNumber(content, matcher.start());
                int applied = Math.min(penaltyEach, maxPenalty - totalDeducted);
                totalDeducted += applied;
                warnings.add(new HealthWarning(
                        getName(),
                        path,
                        lineNumber,
                        "Empty catch block silently swallows exceptions.",
                        applied));
                if (totalDeducted >= maxPenalty) {
                    return warnings;
                }
            }
        }

        return warnings;
    }

    private int countLineNumber(String text, int charOffset) {
        int line = 1;
        for (int i = 0; i < charOffset && i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                line++;
            }
        }
        return line;
    }
}
