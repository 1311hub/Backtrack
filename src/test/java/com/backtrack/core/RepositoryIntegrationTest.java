package com.backtrack.core;

import com.backtrack.diff.FileDiff;
import com.backtrack.exception.BacktrackException;
import com.backtrack.merge.MergeResult;
import com.backtrack.model.Commit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RepositoryIntegrationTest {

    @TempDir
    Path tempDir;

    @Test
    void fullWorkflowPersistenceBranchMergeAndRollback() throws Exception {
        Repository repo = Repository.init(tempDir);
        Path mainFile = tempDir.resolve("Main.java");
        Files.writeString(mainFile, "public class Main {\n    int v = 1;\n}\n", StandardCharsets.UTF_8);

        repo.trackFile("Main.java");
        Commit c1 = repo.commit("Initial commit with Main class");
        assertEquals(100, c1.getHealthReport().getScore());
        assertEquals(40, c1.getId().length()); // SHA-1 hex length

        // Create and switch to feature branch
        repo.createBranch("feature");
        repo.switchBranch("feature");
        Path helperFile = tempDir.resolve("Helper.java");
        Files.writeString(helperFile, "public class Helper {}\n", StandardCharsets.UTF_8);
        repo.trackFile("Helper.java");
        Commit c2 = repo.commit("Add Helper class on feature branch");

        // Switch back to main: Helper.java should be removed from working tree cleanly
        repo.switchBranch("main");
        assertFalse(Files.exists(helperFile));

        // Update Main.java on main branch
        Files.writeString(mainFile, "public class Main {\n    int v = 2;\n}\n", StandardCharsets.UTF_8);
        Commit c3 = repo.commit("Increment version number on main");

        // Clean 3-way merge of feature into main
        MergeResult mergeResult = repo.merge("feature");
        assertFalse(mergeResult.hasConflicts());
        assertTrue(Files.exists(helperFile));
        assertTrue(repo.getHeadCommit().orElseThrow().isMergeCommit());

        // Reopen repository from disk and verify persisted history & branches
        Repository reopened = Repository.open(tempDir);
        assertEquals(2, reopened.getBranches().size());
        assertEquals(3, reopened.getBranchHistory("main").size()); // c1 -> c3 -> mergeCommit
        assertEquals(2, reopened.getBranchHistory("feature").size()); // c1 -> c2

        // Diff between c1 and c3
        List<FileDiff> diffs = reopened.diffCommits(c1.getShortId(), c3.getShortId());
        assertTrue(diffs.stream().anyMatch(d -> d.getFilePath().equals("Main.java") && d.getStatus() == FileDiff.Status.MODIFIED));

        // Restore working files back to c1
        reopened.restoreWorkingFiles(c1.getId());
        String restoredContent = Files.readString(mainFile, StandardCharsets.UTF_8);
        assertTrue(restoredContent.contains("int v = 1;"));
        assertFalse(Files.exists(helperFile));
    }

    @Test
    void preventsLosingUncommittedChangesOnBranchSwitch() throws Exception {
        Repository repo = Repository.init(tempDir);
        Path notes = tempDir.resolve("notes.txt");
        Files.writeString(notes, "v1\n", StandardCharsets.UTF_8);
        repo.trackFile("notes.txt");
        repo.commit("Add initial notes");

        repo.createBranch("other");
        Files.writeString(notes, "unsaved local edit\n", StandardCharsets.UTF_8);

        BacktrackException ex = assertThrows(BacktrackException.class, () -> repo.switchBranch("other"));
        assertEquals(BacktrackException.ErrorCode.INVALID_OPERATION, ex.getErrorCode());
    }

    @Test
    void mergeConflictMarksFileAndResolvesOnCommit() throws Exception {
        Repository repo = Repository.init(tempDir);
        Path app = tempDir.resolve("App.java");
        Files.writeString(app, "String env = \"local\";\n", StandardCharsets.UTF_8);
        repo.trackFile("App.java");
        repo.commit("Set initial local environment");

        repo.createBranch("prod");
        repo.switchBranch("prod");
        Files.writeString(app, "String env = \"production\";\n", StandardCharsets.UTF_8);
        repo.commit("Configure production environment");

        repo.switchBranch("main");
        Files.writeString(app, "String env = \"staging\";\n", StandardCharsets.UTF_8);
        repo.commit("Configure staging environment");

        MergeResult result = repo.merge("prod");
        assertTrue(result.hasConflicts());
        String conflictedText = Files.readString(app, StandardCharsets.UTF_8);
        assertTrue(conflictedText.contains("<<<<<<< main"));
        assertTrue(repo.getPendingMergeBranch().isPresent());

        // Attempting to commit without resolving markers triggers UnresolvedConflictRule (-40)
        assertEquals(60, repo.previewCommitHealth("Attempt commit with markers").getScore());

        // Resolve conflict and commit
        Files.writeString(app, "String env = \"production\";\n", StandardCharsets.UTF_8);
        Commit resolvedCommit = repo.commit("Resolve environment conflict in favor of production");
        assertTrue(resolvedCommit.isMergeCommit());
        assertEquals(100, resolvedCommit.getHealthReport().getScore());
    }
}
