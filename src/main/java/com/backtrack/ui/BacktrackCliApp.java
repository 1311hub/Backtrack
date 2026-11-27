package com.backtrack.ui;

import com.backtrack.core.Repository;
import com.backtrack.diff.FileDiff;
import com.backtrack.exception.BacktrackException;
import com.backtrack.health.HealthReport;
import com.backtrack.merge.MergeResult;
import com.backtrack.model.Branch;
import com.backtrack.model.Commit;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

/**
 * Menu-driven console interface for BACKTRACK.
 */
public class BacktrackCliApp {
    private final Scanner scanner;
    private Repository repository;

    public BacktrackCliApp() {
        this.scanner = new Scanner(System.in);
    }

    public void run(Path initialRepoPath) {
        System.out.println("====================================================");
        System.out.println("  BACKTRACK - Local Version Control & Commit Safety");
        System.out.println("====================================================");

        if (initialRepoPath != null && Repository.isRepository(initialRepoPath)) {
            try {
                repository = Repository.open(initialRepoPath);
                System.out.println("Opened repository: " + repository.getRootDirectory());
            } catch (BacktrackException e) {
                System.out.println("Could not open initial path: " + e.getMessage());
            }
        }

        boolean running = true;
        while (running) {
            printMenu();
            String choice = prompt("Choose option");
            try {
                switch (choice) {
                    case "1" -> handleInit();
                    case "2" -> handleOpen();
                    case "3" -> handleTrackFile();
                    case "4" -> handleTrackAll();
                    case "5" -> handleStatus();
                    case "6" -> handleDiffWorking();
                    case "7" -> handlePreviewHealth();
                    case "8" -> handleCommit();
                    case "9" -> handleHistory();
                    case "10" -> handleCreateBranch();
                    case "11" -> handleSwitchBranch();
                    case "12" -> handleMergeBranch();
                    case "13" -> handleCompareCommits();
                    case "14" -> handleRestoreCommit();
                    case "15" -> handleRollbackBranch();
                    case "0" -> running = false;
                    default -> System.out.println("Invalid option. Enter 0-15.");
                }
            } catch (BacktrackException e) {
                System.out.println("Error " + e);
            } catch (Exception e) {
                System.out.println("Unexpected error: " + e.getMessage());
            }
        }
        System.out.println("Goodbye!");
    }

    private void printMenu() {
        System.out.println();
        if (repository == null) {
            System.out.println("Active Repo: <none>");
        } else {
            System.out.println("Active Repo: " + repository.getRootDirectory()
                    + " | Branch: " + repository.getCurrentBranchName()
                    + " | Tracked: " + repository.getTrackedFiles().size());
        }
        System.out.println(" 1. Init repository           9. View commit history");
        System.out.println(" 2. Open repository          10. Create branch");
        System.out.println(" 3. Track file               11. Switch branch");
        System.out.println(" 4. Track all text files     12. Merge branch (3-way)");
        System.out.println(" 5. Working tree status      13. Diff two commits");
        System.out.println(" 6. Diff working changes     14. Restore working files to commit");
        System.out.println(" 7. Preview Commit Health    15. Rollback branch to commit");
        System.out.println(" 8. Commit snapshot           0. Exit");
    }

    private void handleInit() throws BacktrackException {
        Path path = Paths.get(prompt("Directory path to initialize"));
        repository = Repository.init(path);
        System.out.println("Initialized empty BACKTRACK repository at " + repository.getRootDirectory());
    }

    private void handleOpen() throws BacktrackException {
        Path path = Paths.get(prompt("Repository directory path"));
        repository = Repository.open(path);
        System.out.println("Opened repository at " + repository.getRootDirectory());
    }

    private void handleTrackFile() throws BacktrackException {
        requireRepo();
        String file = prompt("Relative path to track");
        repository.trackFile(file);
        System.out.println("Tracked: " + file);
    }

    private void handleTrackAll() throws BacktrackException {
        requireRepo();
        List<String> added = repository.trackAllFiles();
        System.out.println("Newly tracked " + added.size() + " file(s): " + added);
    }

    private void handleStatus() throws BacktrackException {
        requireRepo();
        Map<String, FileDiff.Status> status = repository.getWorkingStatus();
        System.out.println("Branch: " + repository.getCurrentBranchName());
        if (status.isEmpty()) {
            System.out.println("  No tracked files.");
        } else {
            status.forEach((file, st) -> System.out.println("  [" + st + "] " + file));
        }
        List<String> untracked = repository.getUntrackedFiles();
        if (!untracked.isEmpty()) {
            System.out.println("Untracked files: " + untracked);
        }
    }

    private void handleDiffWorking() throws BacktrackException {
        requireRepo();
        List<FileDiff> diffs = repository.diffWorkingTree();
        boolean any = false;
        for (FileDiff diff : diffs) {
            if (diff.getStatus() != FileDiff.Status.UNCHANGED) {
                System.out.print(diff.formatUnified());
                any = true;
            }
        }
        if (!any) {
            System.out.println("No changes compared to HEAD.");
        }
    }

    private void handlePreviewHealth() throws BacktrackException {
        requireRepo();
        String msg = prompt("Candidate commit message");
        HealthReport report = repository.previewCommitHealth(msg);
        printHealthBar(report);
    }

    private void handleCommit() throws BacktrackException {
        requireRepo();
        String msg = prompt("Commit message");
        HealthReport preview = repository.previewCommitHealth(msg);
        printHealthBar(preview);
        if (preview.getScore() < 50) {
            String confirm = prompt("Commit health is RISKY (<50). Proceed anyway? (y/N)");
            if (!confirm.equalsIgnoreCase("y")) {
                System.out.println("Commit cancelled.");
                return;
            }
        }
        Commit commit = repository.commit(msg);
        System.out.println("Committed " + commit);
    }

    private void handleHistory() throws BacktrackException {
        requireRepo();
        List<Commit> history = repository.getBranchHistory(repository.getCurrentBranchName());
        if (history.isEmpty()) {
            System.out.println("No commits on branch '" + repository.getCurrentBranchName() + "'.");
            return;
        }
        for (Commit c : history) {
            System.out.println("* " + c.getShortId() + " | " + c.getFormattedTimestamp()
                    + " | Health " + c.getHealthReport().getScore() + "/100 (" + c.getHealthReport().getRating().getLabel() + ")"
                    + " | " + c.getMessage());
        }
    }

    private void handleCreateBranch() throws BacktrackException {
        requireRepo();
        String name = prompt("New branch name");
        Branch branch = repository.createBranch(name);
        System.out.println("Created branch: " + branch);
    }

    private void handleSwitchBranch() throws BacktrackException {
        requireRepo();
        System.out.println("Available branches: " + repository.getBranches().keySet());
        String name = prompt("Branch to switch to");
        repository.switchBranch(name);
        System.out.println("Switched to branch '" + name + "'.");
    }

    private void handleMergeBranch() throws BacktrackException {
        requireRepo();
        System.out.println("Available branches: " + repository.getBranches().keySet());
        String source = prompt("Source branch to merge into '" + repository.getCurrentBranchName() + "'");
        MergeResult result = repository.merge(source);
        System.out.println(result.formatSummary());
    }

    private void handleCompareCommits() throws BacktrackException {
        requireRepo();
        String oldId = prompt("Older commit ID (or short prefix)");
        String newId = prompt("Newer commit ID (or short prefix)");
        List<FileDiff> diffs = repository.diffCommits(oldId, newId);
        for (FileDiff diff : diffs) {
            if (diff.getStatus() != FileDiff.Status.UNCHANGED) {
                System.out.print(diff.formatUnified());
            }
        }
    }

    private void handleRestoreCommit() throws BacktrackException {
        requireRepo();
        String id = prompt("Commit ID (or short prefix) to restore working files from");
        Commit restored = repository.restoreWorkingFiles(id);
        System.out.println("Restored working files to commit " + restored.getShortId() + ": " + restored.getMessage());
    }

    private void handleRollbackBranch() throws BacktrackException {
        requireRepo();
        String id = prompt("Commit ID (or short prefix) to rollback branch pointer to");
        Commit rolled = repository.rollbackBranchTo(id);
        System.out.println("Rolled back branch '" + repository.getCurrentBranchName()
                + "' to " + rolled.getShortId() + ": " + rolled.getMessage());
    }

    private void printHealthBar(HealthReport report) {
        int filled = report.getScore() / 5;
        String bar = "[" + "#".repeat(filled) + "-".repeat(20 - filled) + "]";
        System.out.println(bar + " " + report.formatSummary());
    }

    private void requireRepo() throws BacktrackException {
        if (repository == null) {
            throw new BacktrackException(BacktrackException.ErrorCode.INVALID_REPOSITORY,
                    "No repository is open. Choose option 1 (Init) or 2 (Open) first.");
        }
    }

    private String prompt(String label) {
        System.out.print(label + ": ");
        return scanner.nextLine().trim();
    }
}
