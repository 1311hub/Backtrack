package com.backtrack.health;

import com.backtrack.diff.DiffEngine;
import com.backtrack.diff.FileDiff;
import com.backtrack.model.FileVersion;
import com.backtrack.model.Snapshot;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CommitHealthMeterTest {

    private final DiffEngine diffEngine = new DiffEngine();
    private final CommitHealthMeter meter = new CommitHealthMeter();

    @Test
    void cleanCommitScores100AndIsSafe() {
        Snapshot prev = Snapshot.empty();
        Snapshot curr = new Snapshot(Map.of("Main.java", new FileVersion("Main.java",
                "public class Main {\n    public static void main(String[] args) {\n        System.out.println(\"Hi\");\n    }\n}\n")));
        List<FileDiff> diffs = diffEngine.diffSnapshots(prev, curr);

        HealthReport report = meter.evaluate(new HealthContext("Add Main class greeting", prev, curr, diffs));

        assertEquals(100, report.getScore());
        assertEquals(HealthRating.SAFE, report.getRating());
        assertTrue(report.getWarnings().isEmpty());
    }

    @Test
    void vagueMessageDeducts15Points() {
        Snapshot curr = new Snapshot(Map.of("A.txt", new FileVersion("A.txt", "hello")));
        List<FileDiff> diffs = diffEngine.diffSnapshots(Snapshot.empty(), curr);

        HealthReport report = meter.evaluate(new HealthContext("update", Snapshot.empty(), curr, diffs));

        assertEquals(85, report.getScore());
        assertEquals(HealthRating.SAFE, report.getRating());
        assertEquals(1, report.getWarnings().size());
    }

    @Test
    void todoFixmeAndEmptyCatchRespectMaxCaps() {
        String code = """
                public class Service {
                    // TODO: first task
                    // FIXME: second task
                    // TODO: third task (exceeds max cap of -20)
                    public void run() {
                        try {
                            work();
                        } catch (IllegalArgumentException e) {}
                        try {
                            work();
                        } catch (Exception ex) {
                            // silently ignored
                        }
                        try {
                            work();
                        } catch (Throwable t) { }
                    }
                    private void work() {}
                }
                """;
        Snapshot curr = new Snapshot(Map.of("Service.java", new FileVersion("Service.java", code)));
        List<FileDiff> diffs = diffEngine.diffSnapshots(Snapshot.empty(), curr);

        HealthReport report = meter.evaluate(new HealthContext("Add service execution logic", Snapshot.empty(), curr, diffs));

        // 100 - 20 (max TODO/FIXME) - 30 (max empty catch) = 50 -> Needs Attention
        assertEquals(50, report.getScore());
        assertEquals(HealthRating.NEEDS_ATTENTION, report.getRating());
    }

    @Test
    void unresolvedConflictMarkersDropScoreBy40() {
        String conflicted = """
                <<<<<<< main
                int x = 1;
                =======
                int x = 2;
                >>>>>>> feature
                """;
        Snapshot curr = new Snapshot(Map.of("App.java", new FileVersion("App.java", conflicted)));
        List<FileDiff> diffs = diffEngine.diffSnapshots(Snapshot.empty(), curr);

        HealthReport report = meter.evaluate(new HealthContext("fix", Snapshot.empty(), curr, diffs));

        // 100 - 15 (vague "fix") - 40 (unresolved conflicts) = 45 -> Risky
        assertEquals(45, report.getScore());
        assertEquals(HealthRating.RISKY, report.getRating());
    }

    @Test
    void largeDiffRuleFiresAtThresholds() {
        StringBuilder big = new StringBuilder();
        for (int i = 1; i <= 120; i++) {
            big.append("int line").append(i).append(" = ").append(i).append(";\n");
        }
        Snapshot curr = new Snapshot(Map.of("Big.java", new FileVersion("Big.java", big.toString())));
        List<FileDiff> diffs = diffEngine.diffSnapshots(Snapshot.empty(), curr);

        HealthReport report = meter.evaluate(new HealthContext("Generate 120 configuration fields", Snapshot.empty(), curr, diffs));
        assertEquals(90, report.getScore());

        StringBuilder huge = new StringBuilder();
        for (int i = 1; i <= 260; i++) {
            huge.append("int line").append(i).append(" = ").append(i).append(";\n");
        }
        Snapshot hugeSnap = new Snapshot(Map.of("Huge.java", new FileVersion("Huge.java", huge.toString())));
        List<FileDiff> hugeDiffs = diffEngine.diffSnapshots(Snapshot.empty(), hugeSnap);

        HealthReport hugeReport = meter.evaluate(new HealthContext("Generate 260 configuration fields", Snapshot.empty(), hugeSnap, hugeDiffs));
        assertEquals(80, hugeReport.getScore());
    }

    @Test
    void strategyPatternAllowsAddingCustomRuleWithoutModifyingMeter() {
        CommitHealthMeter customMeter = new CommitHealthMeter(CommitHealthMeter.defaultRules());
        customMeter.addRule(new HealthRule() {
            @Override
            public String getName() {
                return "System.out.println Check";
            }

            @Override
            public String getDescription() {
                return "Flags debug print statements";
            }

            @Override
            public List<HealthWarning> evaluate(HealthContext context) {
                boolean hasPrint = context.getCurrentSnapshot().getFiles().values().stream()
                        .anyMatch(f -> f.getContent().contains("System.out.println"));
                return hasPrint
                        ? List.of(new HealthWarning(getName(), "Debug print found", 5))
                        : List.of();
            }
        });

        Snapshot curr = new Snapshot(Map.of("Demo.java", new FileVersion("Demo.java", "System.out.println(1);")));
        HealthReport report = customMeter.evaluate(new HealthContext("Add demo print check", Snapshot.empty(), curr, List.of()));

        assertEquals(95, report.getScore());
    }
}
