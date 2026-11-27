package com.backtrack.merge;

import com.backtrack.diff.DiffEngine;
import com.backtrack.health.HealthReport;
import com.backtrack.model.Commit;
import com.backtrack.model.FileVersion;
import com.backtrack.model.Snapshot;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MergeManagerTest {

    private final MergeManager mergeManager = new MergeManager(new DiffEngine());
    private final HealthReport okReport = new HealthReport(100, List.of());

    @Test
    void mergesNonOverlappingChangesInSameFileCleanly() {
        Commit base = new Commit("base", Instant.now(), null, null, "main",
                new Snapshot(Map.of("Main.java", new FileVersion("Main.java",
                        "line 1\nline 2\nline 3\nline 4\nline 5"))),
                okReport);

        Commit ours = new Commit("ours edits line 1", Instant.now().plusSeconds(1), base.getId(), null, "main",
                new Snapshot(Map.of("Main.java", new FileVersion("Main.java",
                        "line 1 UPDATED BY MAIN\nline 2\nline 3\nline 4\nline 5"))),
                okReport);

        Commit theirs = new Commit("theirs edits line 5", Instant.now().plusSeconds(2), base.getId(), null, "feature",
                new Snapshot(Map.of("Main.java", new FileVersion("Main.java",
                        "line 1\nline 2\nline 3\nline 4\nline 5 UPDATED BY FEATURE"))),
                okReport);

        Map<String, Commit> graph = new HashMap<>();
        graph.put(base.getId(), base);
        graph.put(ours.getId(), ours);
        graph.put(theirs.getId(), theirs);

        MergeResult result = mergeManager.merge("main", "feature", graph, ours.getId(), theirs.getId());

        assertFalse(result.hasConflicts());
        assertEquals(base.getId(), result.getCommonAncestorCommitId());
        String merged = result.getMergedSnapshot().getFile("Main.java").orElseThrow().getContent();
        assertTrue(merged.contains("line 1 UPDATED BY MAIN"));
        assertTrue(merged.contains("line 5 UPDATED BY FEATURE"));
    }

    @Test
    void detectsOverlappingEditsAndEmitsConflictMarkers() {
        Commit base = new Commit("base", Instant.now(), null, null, "main",
                new Snapshot(Map.of("Config.txt", new FileVersion("Config.txt", "port=8080\nmode=dev"))),
                okReport);

        Commit ours = new Commit("main sets 9090", Instant.now().plusSeconds(1), base.getId(), null, "main",
                new Snapshot(Map.of("Config.txt", new FileVersion("Config.txt", "port=9090\nmode=dev"))),
                okReport);

        Commit theirs = new Commit("feature sets 7070", Instant.now().plusSeconds(2), base.getId(), null, "feature",
                new Snapshot(Map.of("Config.txt", new FileVersion("Config.txt", "port=7070\nmode=dev"))),
                okReport);

        Map<String, Commit> graph = Map.of(
                base.getId(), base,
                ours.getId(), ours,
                theirs.getId(), theirs
        );

        MergeResult result = mergeManager.merge("main", "feature", graph, ours.getId(), theirs.getId());

        assertTrue(result.hasConflicts());
        assertEquals(1, result.getConflicts().size());
        String content = result.getMergedSnapshot().getFile("Config.txt").orElseThrow().getContent();
        assertTrue(content.contains("<<<<<<< main"));
        assertTrue(content.contains("port=9090"));
        assertTrue(content.contains("======="));
        assertTrue(content.contains("port=7070"));
        assertTrue(content.contains(">>>>>>> feature"));
    }

    @Test
    void detectsModifyVsDeleteConflict() {
        Commit base = new Commit("base", Instant.now(), null, null, "main",
                new Snapshot(Map.of("Notes.txt", new FileVersion("Notes.txt", "initial"))),
                okReport);

        Commit ours = new Commit("main deletes file", Instant.now().plusSeconds(1), base.getId(), null, "main",
                Snapshot.empty(),
                okReport);

        Commit theirs = new Commit("feature modifies file", Instant.now().plusSeconds(2), base.getId(), null, "feature",
                new Snapshot(Map.of("Notes.txt", new FileVersion("Notes.txt", "updated notes"))),
                okReport);

        Map<String, Commit> graph = Map.of(
                base.getId(), base,
                ours.getId(), ours,
                theirs.getId(), theirs
        );

        MergeResult result = mergeManager.merge("main", "feature", graph, ours.getId(), theirs.getId());

        assertTrue(result.hasConflicts());
        assertEquals("Notes.txt", result.getConflicts().get(0).getFilePath());
    }
}
