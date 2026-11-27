package com.backtrack.core;

import com.backtrack.diff.DiffEngine;
import com.backtrack.diff.FileDiff;
import com.backtrack.exception.BacktrackException;
import com.backtrack.health.CommitHealthMeter;
import com.backtrack.health.HealthContext;
import com.backtrack.health.HealthReport;
import com.backtrack.merge.MergeManager;
import com.backtrack.merge.MergeResult;
import com.backtrack.model.Branch;
import com.backtrack.model.Commit;
import com.backtrack.model.FileVersion;
import com.backtrack.model.Snapshot;
import com.backtrack.storage.RepositoryStorage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Central BACKTRACK repository facade owning branches, tracked files, commit history,
 * diffing, three-way merging, rollback, and Commit Health Meter evaluation.
 */
public class Repository {
    public static final String DEFAULT_BRANCH = "main";

    private static final Set<String> IGNORED_DIRS = Set.of(
            ".backtrack", ".git", ".idea", ".vscode", "target", "build", "out", "bin", "node_modules"
    );

    private static final Set<String> BINARY_EXTENSIONS = Set.of(
            ".class", ".jar", ".war", ".exe", ".dll", ".so", ".dylib",
            ".png", ".jpg", ".jpeg", ".gif", ".bmp", ".ico", ".webp",
            ".pdf", ".zip", ".gz", ".tar", ".7z", ".rar", ".mp3", ".mp4"
    );

    private final Path rootDirectory;
    private final RepositoryStorage storage;
    private final Map<String, Branch> branches;
    private final Map<String, Commit> commits;
    private final LinkedList<String> timeline;
    private final List<String> trackedFiles;
    private final DiffEngine diffEngine;
    private final MergeManager mergeManager;
    private final CommitHealthMeter healthMeter;

    private String currentBranchName;
    private String pendingMergeBranch;

    private Repository(
            Path rootDirectory,
            RepositoryStorage storage,
            Map<String, Branch> branches,
            Map<String, Commit> commits,
            LinkedList<String> timeline,
            List<String> trackedFiles,
            String currentBranchName,
            String pendingMergeBranch,
            CommitHealthMeter healthMeter) {
        this.rootDirectory = rootDirectory.toAbsolutePath().normalize();
        this.storage = storage;
        this.branches = branches;
        this.commits = commits;
        this.timeline = timeline;
        this.trackedFiles = trackedFiles;
        this.currentBranchName = currentBranchName;
        this.pendingMergeBranch = pendingMergeBranch;
        this.diffEngine = new DiffEngine();
        this.mergeManager = new MergeManager(this.diffEngine);
        this.healthMeter = healthMeter == null ? new CommitHealthMeter() : healthMeter;
    }

    public static boolean isRepository(Path directory) {
        return directory != null && new RepositoryStorage(directory).exists();
    }

    /**
     * Initializes a new BACKTRACK repository in {@code directory} with an initial {@code main} branch.
     */
    public static Repository init(Path directory) throws BacktrackException {
        return init(directory, new CommitHealthMeter());
    }

    public static Repository init(Path directory, CommitHealthMeter healthMeter) throws BacktrackException {
        Objects.requireNonNull(directory, "directory must not be null");
        Path normalized = directory.toAbsolutePath().normalize();
        try {
            Files.createDirectories(normalized);
        } catch (IOException e) {
            throw new BacktrackException(BacktrackException.ErrorCode.IO_ERROR,
                    "Could not create repository directory: " + e.getMessage(), e);
        }

        RepositoryStorage storage = new RepositoryStorage(normalized);
        if (storage.exists()) {
            throw new BacktrackException(BacktrackException.ErrorCode.REPOSITORY_ALREADY_EXISTS,
                    "A BACKTRACK repository already exists at " + normalized);
        }

        storage.initializeStructure();
        Map<String, Branch> branches = new HashMap<>();
        Branch mainBranch = new Branch(DEFAULT_BRANCH);
        branches.put(DEFAULT_BRANCH, mainBranch);

        Repository repo = new Repository(
                normalized,
                storage,
                branches,
                new HashMap<>(),
                new LinkedList<>(),
                new ArrayList<>(),
                DEFAULT_BRANCH,
                null,
                healthMeter);
        storage.saveBranch(mainBranch);
        repo.persistConfig();
        return repo;
    }

    /**
     * Opens an existing BACKTRACK repository from disk.
     */
    public static Repository open(Path directory) throws BacktrackException {
        return open(directory, new CommitHealthMeter());
    }

    public static Repository open(Path directory, CommitHealthMeter healthMeter) throws BacktrackException {
        Objects.requireNonNull(directory, "directory must not be null");
        Path normalized = directory.toAbsolutePath().normalize();
        RepositoryStorage storage = new RepositoryStorage(normalized);
        if (!storage.exists()) {
            throw new BacktrackException(BacktrackException.ErrorCode.INVALID_REPOSITORY,
                    "Not a BACKTRACK repository (missing .backtrack): " + normalized);
        }

        RepositoryStorage.RepoConfigData config = storage.loadConfig();
        Map<String, Branch> branches = storage.loadBranches();
        if (!branches.containsKey(config.currentBranch())) {
            branches.put(DEFAULT_BRANCH, new Branch(DEFAULT_BRANCH));
        }
        Map<String, Commit> commits = storage.loadCommits();

        List<String> tracked = new ArrayList<>(new TreeSet<>(config.trackedFiles()));
        return new Repository(
                normalized,
                storage,
                branches,
                commits,
                config.timeline(),
                tracked,
                config.currentBranch(),
                config.pendingMergeBranch(),
                healthMeter);
    }

    public Path getRootDirectory() {
        return rootDirectory;
    }

    public DiffEngine getDiffEngine() {
        return diffEngine;
    }

    public CommitHealthMeter getHealthMeter() {
        return healthMeter;
    }

    public String getCurrentBranchName() {
        return currentBranchName;
    }

    public Branch getCurrentBranch() {
        return branches.get(currentBranchName);
    }

    public Optional<String> getPendingMergeBranch() {
        return Optional.ofNullable(pendingMergeBranch);
    }

    public Map<String, Branch> getBranches() {
        return Collections.unmodifiableMap(branches);
    }

    public List<String> getTrackedFiles() {
        return Collections.unmodifiableList(trackedFiles);
    }

    public Optional<Commit> getHeadCommit() {
        Branch current = getCurrentBranch();
        if (current == null || current.getHeadCommitId().isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(commits.get(current.getHeadCommitId().get()));
    }

    public Snapshot getHeadSnapshot() {
        return getHeadCommit().map(Commit::getSnapshot).orElseGet(Snapshot::empty);
    }

    /**
     * Tracks a single text/code file inside the repository.
     */
    public void trackFile(String relativePath) throws BacktrackException {
        Path resolved = resolveWithinRepo(relativePath);
        String normalized = toRelativeNormalized(resolved);
        if (!Files.isRegularFile(resolved)) {
            throw new BacktrackException(BacktrackException.ErrorCode.FILE_NOT_FOUND,
                    "Cannot track missing file: " + normalized);
        }
        if (!trackedFiles.contains(normalized)) {
            trackedFiles.add(normalized);
            Collections.sort(trackedFiles);
            persistConfig();
        }
    }

    /**
     * Stops tracking a file without deleting it from the working directory.
     */
    public void untrackFile(String relativePath) throws BacktrackException {
        String normalized = FileVersion.normalizePath(relativePath);
        if (!trackedFiles.remove(normalized)) {
            throw new BacktrackException(BacktrackException.ErrorCode.FILE_NOT_FOUND,
                    "File is not currently tracked: " + normalized);
        }
        persistConfig();
    }

    /**
     * Scans the repository directory and tracks all eligible text/code files.
     *
     * @return list of newly added file paths
     */
    public List<String> trackAllFiles() throws BacktrackException {
        List<String> discovered = discoverTextFiles();
        List<String> newlyTracked = new ArrayList<>();
        for (String path : discovered) {
            if (!trackedFiles.contains(path)) {
                trackedFiles.add(path);
                newlyTracked.add(path);
            }
        }
        if (!newlyTracked.isEmpty()) {
            Collections.sort(trackedFiles);
            persistConfig();
        }
        return Collections.unmodifiableList(newlyTracked);
    }

    /**
     * Lists untracked eligible text/code files currently present in the working directory.
     */
    public List<String> getUntrackedFiles() throws BacktrackException {
        List<String> discovered = discoverTextFiles();
        List<String> untracked = new ArrayList<>();
        for (String path : discovered) {
            if (!trackedFiles.contains(path)) {
                untracked.add(path);
            }
        }
        return Collections.unmodifiableList(untracked);
    }

    /**
     * Computes status of each tracked file relative to the current branch's HEAD snapshot.
     */
    public Map<String, FileDiff.Status> getWorkingStatus() throws BacktrackException {
        Snapshot head = getHeadSnapshot();
        Snapshot working = buildWorkingSnapshot();
        List<FileDiff> diffs = diffEngine.diffSnapshots(head, working);
        Map<String, FileDiff.Status> statusMap = new LinkedHashMap<>();
        for (FileDiff diff : diffs) {
            statusMap.put(diff.getFilePath(), diff.getStatus());
        }
        return Collections.unmodifiableMap(statusMap);
    }

    public boolean hasUncommittedChanges() throws BacktrackException {
        for (FileDiff diff : diffWorkingTree()) {
            if (diff.getStatus() != FileDiff.Status.UNCHANGED) {
                return true;
            }
        }
        return pendingMergeBranch != null;
    }

    /**
     * Reads all tracked files from disk into an immutable Snapshot.
     */
    public Snapshot buildWorkingSnapshot() throws BacktrackException {
        Map<String, FileVersion> map = new HashMap<>();
        for (String relPath : trackedFiles) {
            Path abs = rootDirectory.resolve(relPath);
            if (Files.isRegularFile(abs)) {
                try {
                    String content = Files.readString(abs, StandardCharsets.UTF_8);
                    map.put(relPath, new FileVersion(relPath, content));
                } catch (IOException e) {
                    throw new BacktrackException(BacktrackException.ErrorCode.IO_ERROR,
                            "Failed to read tracked file '" + relPath + "': " + e.getMessage(), e);
                }
            }
        }
        return new Snapshot(map);
    }

    /**
     * Evaluates the Commit Health Meter on the current working tree without creating a commit.
     */
    public HealthReport previewCommitHealth(String message) throws BacktrackException {
        Snapshot previous = getHeadSnapshot();
        Snapshot current = buildWorkingSnapshot();
        List<FileDiff> diffs = diffEngine.diffSnapshots(previous, current);
        HealthContext context = new HealthContext(message, previous, current, diffs);
        return healthMeter.evaluate(context);
    }

    /**
     * Saves an immutable snapshot of all tracked files on the current branch,
     * computing its SHA-1 commit id and Commit Health Meter score.
     */
    public Commit commit(String message) throws BacktrackException {
        if (trackedFiles.isEmpty()) {
            throw new BacktrackException(BacktrackException.ErrorCode.NOTHING_TO_COMMIT,
                    "No files are tracked yet. Track at least one file before committing.");
        }

        Snapshot previous = getHeadSnapshot();
        Snapshot current = buildWorkingSnapshot();
        List<FileDiff> diffs = diffEngine.diffSnapshots(previous, current);

        boolean anyChanged = diffs.stream().anyMatch(d -> d.getStatus() != FileDiff.Status.UNCHANGED);
        boolean isFirstCommit = getHeadCommit().isEmpty();
        if (!isFirstCommit && !anyChanged && pendingMergeBranch == null) {
            throw new BacktrackException(BacktrackException.ErrorCode.NOTHING_TO_COMMIT,
                    "Working tree matches the latest commit on '" + currentBranchName + "'.");
        }

        String safeMessage = message == null ? "" : message.trim();
        HealthReport report = healthMeter.evaluate(new HealthContext(safeMessage, previous, current, diffs));

        Branch currentBranch = getCurrentBranch();
        String parentId = currentBranch.getHeadCommitId().orElse(null);
        String mergeParentId = null;
        if (pendingMergeBranch != null && branches.containsKey(pendingMergeBranch)) {
            mergeParentId = branches.get(pendingMergeBranch).getHeadCommitId().orElse(null);
        }

        Commit commit = new Commit(
                safeMessage,
                Instant.now(),
                parentId,
                mergeParentId,
                currentBranchName,
                current,
                report);

        commits.put(commit.getId(), commit);
        currentBranch.advanceHead(commit.getId());
        timeline.addFirst(commit.getId());
        pendingMergeBranch = null;

        storage.saveCommit(commit);
        storage.saveBranch(currentBranch);
        persistConfig();
        return commit;
    }

    /**
     * Creates a new branch pointing at the current branch's HEAD commit.
     */
    public Branch createBranch(String branchName) throws BacktrackException {
        String clean = validateNewBranchName(branchName);
        Branch current = getCurrentBranch();
        String headId = current == null ? null : current.getHeadCommitId().orElse(null);
        List<String> chain = current == null ? List.of() : current.getCommitIds();
        Branch created = new Branch(clean, headId, chain);
        branches.put(clean, created);
        storage.saveBranch(created);
        return created;
    }

    /**
     * Switches to an existing branch, refusing if uncommitted changes would be overwritten
     * unless {@code discardUncommittedChanges} is true.
     */
    public void switchBranch(String branchName) throws BacktrackException {
        switchBranch(branchName, false);
    }

    public void switchBranch(String branchName, boolean discardUncommittedChanges) throws BacktrackException {
        if (!branches.containsKey(branchName)) {
            throw new BacktrackException(BacktrackException.ErrorCode.BRANCH_NOT_FOUND,
                    "Branch does not exist: " + branchName);
        }
        if (branchName.equals(currentBranchName)) {
            return;
        }
        if (!discardUncommittedChanges && hasUncommittedChanges()) {
            throw new BacktrackException(BacktrackException.ErrorCode.INVALID_OPERATION,
                    "Uncommitted changes detected on '" + currentBranchName
                            + "'. Commit or discard them before switching to '" + branchName + "'.");
        }

        this.currentBranchName = branchName;
        this.pendingMergeBranch = null;
        Snapshot targetSnapshot = getHeadSnapshot();
        applySnapshotToWorkingTree(targetSnapshot);
        persistConfig();
    }

    public void deleteBranch(String branchName) throws BacktrackException {
        if (!branches.containsKey(branchName)) {
            throw new BacktrackException(BacktrackException.ErrorCode.BRANCH_NOT_FOUND,
                    "Branch does not exist: " + branchName);
        }
        if (branchName.equals(currentBranchName)) {
            throw new BacktrackException(BacktrackException.ErrorCode.CANNOT_DELETE_CURRENT_BRANCH,
                    "Cannot delete the active branch '" + branchName + "'. Switch branches first.");
        }
        branches.remove(branchName);
        storage.deleteBranchFile(branchName);
    }

    /**
     * Computes diffs between the current branch HEAD snapshot and the working directory.
     */
    public List<FileDiff> diffWorkingTree() throws BacktrackException {
        return diffEngine.diffSnapshots(getHeadSnapshot(), buildWorkingSnapshot());
    }

    /**
     * Computes line-by-line diffs between any two commits (supporting short SHA-1 prefixes).
     */
    public List<FileDiff> diffCommits(String oldCommitRef, String newCommitRef) throws BacktrackException {
        Commit oldCommit = getCommit(oldCommitRef);
        Commit newCommit = getCommit(newCommitRef);
        return diffEngine.diffSnapshots(oldCommit.getSnapshot(), newCommit.getSnapshot());
    }

    /**
     * Computes line-by-line diff of a single file between a commit and the current working file.
     */
    public FileDiff diffFileWithCommit(String commitRef, String relativePath) throws BacktrackException {
        Commit commit = getCommit(commitRef);
        String normPath = FileVersion.normalizePath(relativePath);
        FileVersion oldVer = commit.getSnapshot().getFile(normPath).orElse(null);
        Snapshot working = buildWorkingSnapshot();
        FileVersion newVer = working.getFile(normPath).orElse(null);
        return diffEngine.diffFile(normPath, oldVer, newVer);
    }

    /**
     * Performs a three-way merge from {@code sourceBranchName} into the active branch.
     * Clean merges automatically record a merge commit; conflicting merges write
     * conflict markers to disk and return the detected conflicts.
     */
    public MergeResult merge(String sourceBranchName) throws BacktrackException {
        if (!branches.containsKey(sourceBranchName)) {
            throw new BacktrackException(BacktrackException.ErrorCode.BRANCH_NOT_FOUND,
                    "Source branch does not exist: " + sourceBranchName);
        }
        if (sourceBranchName.equals(currentBranchName)) {
            throw new BacktrackException(BacktrackException.ErrorCode.INVALID_OPERATION,
                    "Cannot merge branch '" + sourceBranchName + "' into itself.");
        }
        if (hasUncommittedChanges()) {
            throw new BacktrackException(BacktrackException.ErrorCode.INVALID_OPERATION,
                    "Commit or revert uncommitted changes before merging '" + sourceBranchName + "'.");
        }

        Branch target = getCurrentBranch();
        Branch source = branches.get(sourceBranchName);
        String oursId = target.getHeadCommitId().orElse(null);
        String theirsId = source.getHeadCommitId().orElse(null);

        MergeResult result = mergeManager.merge(
                currentBranchName, sourceBranchName, commits, oursId, theirsId);

        if (result.isAlreadyUpToDate()) {
            return result;
        }

        applySnapshotToWorkingTree(result.getMergedSnapshot());

        if (result.hasConflicts()) {
            this.pendingMergeBranch = sourceBranchName;
            persistConfig();
            return result;
        }

        // Clean merge -> automatically create a merge commit with both parent pointers.
        this.pendingMergeBranch = sourceBranchName;
        commit("Merge branch '" + sourceBranchName + "' into " + currentBranchName);
        return result;
    }

    /**
     * Restores the working directory files to match the snapshot of an older commit
     * without erasing commit history.
     */
    public Commit restoreWorkingFiles(String commitIdOrPrefix) throws BacktrackException {
        Commit target = getCommit(commitIdOrPrefix);
        applySnapshotToWorkingTree(target.getSnapshot());
        this.pendingMergeBranch = null;
        persistConfig();
        return target;
    }

    /**
     * Rolls back the active branch pointer to an earlier commit and restores working files.
     */
    public Commit rollbackBranchTo(String commitIdOrPrefix) throws BacktrackException {
        Commit target = getCommit(commitIdOrPrefix);
        Branch current = getCurrentBranch();
        List<String> chain = new ArrayList<>();
        String cursor = target.getId();
        while (cursor != null && commits.containsKey(cursor)) {
            chain.add(cursor);
            cursor = commits.get(cursor).getParentId().orElse(null);
        }
        current.resetHead(target.getId(), chain);
        this.pendingMergeBranch = null;
        applySnapshotToWorkingTree(target.getSnapshot());
        storage.saveBranch(current);
        persistConfig();
        return target;
    }

    public Commit getCommit(String commitIdOrPrefix) throws BacktrackException {
        if (commitIdOrPrefix == null || commitIdOrPrefix.isBlank()) {
            throw new BacktrackException(BacktrackException.ErrorCode.COMMIT_NOT_FOUND,
                    "Commit reference must not be empty.");
        }
        String query = commitIdOrPrefix.trim().toLowerCase(Locale.ROOT);
        if (commits.containsKey(query)) {
            return commits.get(query);
        }
        List<Commit> matches = new ArrayList<>();
        for (Commit c : commits.values()) {
            if (c.getId().toLowerCase(Locale.ROOT).startsWith(query)) {
                matches.add(c);
            }
        }
        if (matches.isEmpty()) {
            throw new BacktrackException(BacktrackException.ErrorCode.COMMIT_NOT_FOUND,
                    "No commit found matching '" + commitIdOrPrefix + "'.");
        }
        if (matches.size() > 1) {
            throw new BacktrackException(BacktrackException.ErrorCode.COMMIT_NOT_FOUND,
                    "Ambiguous commit prefix '" + commitIdOrPrefix + "' matches " + matches.size() + " commits.");
        }
        return matches.get(0);
    }

    /**
     * Returns commits reachable along the given branch, newest first.
     */
    public List<Commit> getBranchHistory(String branchName) throws BacktrackException {
        Branch branch = branches.get(branchName);
        if (branch == null) {
            throw new BacktrackException(BacktrackException.ErrorCode.BRANCH_NOT_FOUND,
                    "Branch does not exist: " + branchName);
        }
        List<Commit> history = new ArrayList<>();
        for (String cid : branch.getCommitIds()) {
            Commit c = commits.get(cid);
            if (c != null) {
                history.add(c);
            }
        }
        return Collections.unmodifiableList(history);
    }

    /**
     * Returns all commits across the repository ordered newest first.
     */
    public List<Commit> getAllCommits() {
        List<Commit> list = new ArrayList<>(commits.values());
        list.sort(Comparator.comparing(Commit::getTimestamp).reversed());
        return Collections.unmodifiableList(list);
    }

    private void applySnapshotToWorkingTree(Snapshot targetSnapshot) throws BacktrackException {
        try {
            // Remove tracked files that do not exist in the target snapshot.
            for (String existingTracked : new ArrayList<>(trackedFiles)) {
                if (!targetSnapshot.containsFile(existingTracked)) {
                    Path abs = rootDirectory.resolve(existingTracked);
                    Files.deleteIfExists(abs);
                }
            }

            // Write all files in target snapshot and align trackedFiles list.
            Set<String> newTracked = new TreeSet<>();
            for (FileVersion fv : targetSnapshot.getFiles().values()) {
                Path abs = resolveWithinRepo(fv.getRelativePath());
                if (abs.getParent() != null) {
                    Files.createDirectories(abs.getParent());
                }
                Files.writeString(abs, fv.getContent(), StandardCharsets.UTF_8);
                newTracked.add(fv.getRelativePath());
            }

            trackedFiles.clear();
            trackedFiles.addAll(newTracked);
        } catch (IOException e) {
            throw new BacktrackException(BacktrackException.ErrorCode.IO_ERROR,
                    "Failed to update working tree: " + e.getMessage(), e);
        }
    }

    private List<String> discoverTextFiles() throws BacktrackException {
        List<String> files = new ArrayList<>();
        try {
            Files.walkFileTree(rootDirectory, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    if (!dir.equals(rootDirectory)) {
                        String name = dir.getFileName().toString();
                        if (IGNORED_DIRS.contains(name)) {
                            return FileVisitResult.SKIP_SUBTREE;
                        }
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (attrs.isRegularFile() && !isBinaryFile(file)) {
                        files.add(toRelativeNormalized(file));
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new BacktrackException(BacktrackException.ErrorCode.IO_ERROR,
                    "Failed to scan repository files: " + e.getMessage(), e);
        }
        Collections.sort(files);
        return files;
    }

    private boolean isBinaryFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        if (dot >= 0) {
            String ext = name.substring(dot);
            return BINARY_EXTENSIONS.contains(ext);
        }
        return false;
    }

    private Path resolveWithinRepo(String relativePath) throws BacktrackException {
        if (relativePath == null || relativePath.isBlank()) {
            throw new BacktrackException(BacktrackException.ErrorCode.INVALID_OPERATION,
                    "File path must not be blank.");
        }
        Path candidate = rootDirectory.resolve(relativePath).normalize();
        if (!candidate.startsWith(rootDirectory) || candidate.equals(rootDirectory)) {
            throw new BacktrackException(BacktrackException.ErrorCode.FILE_OUTSIDE_REPOSITORY,
                    "Path '" + relativePath + "' is outside the repository root.");
        }
        if (candidate.startsWith(storage.getMetaDirectory())) {
            throw new BacktrackException(BacktrackException.ErrorCode.INVALID_OPERATION,
                    "Cannot track internal .backtrack metadata files.");
        }
        return candidate;
    }

    private String toRelativeNormalized(Path absPath) {
        return FileVersion.normalizePath(rootDirectory.relativize(absPath).toString());
    }

    private String validateNewBranchName(String branchName) throws BacktrackException {
        if (branchName == null || branchName.isBlank()) {
            throw new BacktrackException(BacktrackException.ErrorCode.INVALID_OPERATION,
                    "Branch name must not be empty.");
        }
        String clean = branchName.trim();
        if (!clean.matches("[a-zA-Z0-9._/-]+")) {
            throw new BacktrackException(BacktrackException.ErrorCode.INVALID_OPERATION,
                    "Branch name '" + clean + "' contains invalid characters.");
        }
        if (branches.containsKey(clean)) {
            throw new BacktrackException(BacktrackException.ErrorCode.BRANCH_ALREADY_EXISTS,
                    "Branch already exists: " + clean);
        }
        return clean;
    }

    private void persistConfig() throws BacktrackException {
        storage.saveConfig(currentBranchName, trackedFiles, timeline, pendingMergeBranch);
    }
}
