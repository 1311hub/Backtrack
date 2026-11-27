package com.backtrack.diff;

import com.backtrack.model.FileVersion;
import com.backtrack.model.Snapshot;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DiffEngineTest {

    private final DiffEngine diffEngine = new DiffEngine();

    @Test
    void detectsAddedRemovedAndContextLinesUsingLcs() {
        List<String> oldLines = List.of("line 1", "line 2", "line 3", "line 4");
        List<String> newLines = List.of("line 1", "line 2 modified", "line 3", "line 4", "line 5");

        List<DiffLine> diff = diffEngine.diffLines(oldLines, newLines);

        long contextCount = diff.stream().filter(d -> d.getType() == DiffLine.Type.CONTEXT).count();
        long removedCount = diff.stream().filter(d -> d.getType() == DiffLine.Type.REMOVED).count();
        long addedCount = diff.stream().filter(d -> d.getType() == DiffLine.Type.ADDED).count();

        assertEquals(3, contextCount);
        assertEquals(1, removedCount);
        assertEquals(2, addedCount);
    }

    @Test
    void unchangedFilesReportZeroChanges() {
        FileVersion a = new FileVersion("App.java", "class App {}\n");
        FileVersion b = new FileVersion("App.java", "class App {}\n");

        FileDiff fileDiff = diffEngine.diffFile("App.java", a, b);

        assertEquals(FileDiff.Status.UNCHANGED, fileDiff.getStatus());
        assertFalse(fileDiff.hasChanges());
        assertEquals(0, fileDiff.getChangedLineCount());
    }

    @Test
    void diffSnapshotsDetectsAddedModifiedAndDeletedFiles() {
        Snapshot oldSnap = new Snapshot(Map.of(
                "Keep.java", new FileVersion("Keep.java", "int x = 1;"),
                "Edit.java", new FileVersion("Edit.java", "int a = 1;\nint b = 2;"),
                "Drop.java", new FileVersion("Drop.java", "old file")
        ));

        Snapshot newSnap = new Snapshot(Map.of(
                "Keep.java", new FileVersion("Keep.java", "int x = 1;"),
                "Edit.java", new FileVersion("Edit.java", "int a = 1;\nint b = 99;"),
                "New.java", new FileVersion("New.java", "hello\nworld")
        ));

        List<FileDiff> diffs = diffEngine.diffSnapshots(oldSnap, newSnap);
        assertEquals(4, diffs.size());

        FileDiff drop = diffs.stream().filter(d -> d.getFilePath().equals("Drop.java")).findFirst().orElseThrow();
        FileDiff edit = diffs.stream().filter(d -> d.getFilePath().equals("Edit.java")).findFirst().orElseThrow();
        FileDiff keep = diffs.stream().filter(d -> d.getFilePath().equals("Keep.java")).findFirst().orElseThrow();
        FileDiff added = diffs.stream().filter(d -> d.getFilePath().equals("New.java")).findFirst().orElseThrow();

        assertEquals(FileDiff.Status.DELETED, drop.getStatus());
        assertEquals(FileDiff.Status.MODIFIED, edit.getStatus());
        assertEquals(FileDiff.Status.UNCHANGED, keep.getStatus());
        assertEquals(FileDiff.Status.ADDED, added.getStatus());
        assertEquals(2, added.getAddedCount());
    }
}
