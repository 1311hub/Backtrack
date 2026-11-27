package com.backtrack.storage;

import com.backtrack.exception.BacktrackException;
import com.backtrack.health.HealthReport;
import com.backtrack.health.HealthWarning;
import com.backtrack.model.Branch;
import com.backtrack.model.Commit;
import com.backtrack.model.FileVersion;
import com.backtrack.model.Snapshot;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * Handles persistence of BACKTRACK repository metadata, branches, commits, and file blobs
 * using {@code java.nio.file}.
 */
public class RepositoryStorage {
    public static final String META_DIR_NAME = ".backtrack";
    private static final String CONFIG_FILE = "config.properties";
    private static final String BRANCHES_DIR = "branches";
    private static final String COMMITS_DIR = "commits";
    private static final String OBJECTS_DIR = "objects";

    private final Path rootDirectory;
    private final Path metaDirectory;
    private final Path branchesDirectory;
    private final Path commitsDirectory;
    private final Path objectsDirectory;

    public RepositoryStorage(Path rootDirectory) {
        this.rootDirectory = rootDirectory.toAbsolutePath().normalize();
        this.metaDirectory = this.rootDirectory.resolve(META_DIR_NAME);
        this.branchesDirectory = this.metaDirectory.resolve(BRANCHES_DIR);
        this.commitsDirectory = this.metaDirectory.resolve(COMMITS_DIR);
        this.objectsDirectory = this.metaDirectory.resolve(OBJECTS_DIR);
    }

    public Path getRootDirectory() {
        return rootDirectory;
    }

    public Path getMetaDirectory() {
        return metaDirectory;
    }

    public boolean exists() {
        return Files.isDirectory(metaDirectory) && Files.isRegularFile(metaDirectory.resolve(CONFIG_FILE));
    }

    public void initializeStructure() throws BacktrackException {
        try {
            Files.createDirectories(branchesDirectory);
            Files.createDirectories(commitsDirectory);
            Files.createDirectories(objectsDirectory);
        } catch (IOException e) {
            throw new BacktrackException(BacktrackException.ErrorCode.IO_ERROR,
                    "Failed to initialize .backtrack storage directory: " + e.getMessage(), e);
        }
    }

    public void saveConfig(String currentBranch, List<String> trackedFiles,
                           List<String> timeline, String pendingMergeBranch) throws BacktrackException {
        Properties props = new Properties();
        props.setProperty("currentBranch", currentBranch);
        props.setProperty("pendingMergeBranch", pendingMergeBranch == null ? "" : pendingMergeBranch);

        props.setProperty("trackedCount", String.valueOf(trackedFiles.size()));
        for (int i = 0; i < trackedFiles.size(); i++) {
            props.setProperty("tracked." + i, trackedFiles.get(i));
        }

        props.setProperty("timelineCount", String.valueOf(timeline.size()));
        for (int i = 0; i < timeline.size(); i++) {
            props.setProperty("timeline." + i, timeline.get(i));
        }

        writeProperties(metaDirectory.resolve(CONFIG_FILE), props, "BACKTRACK repository configuration");
    }

    public RepoConfigData loadConfig() throws BacktrackException {
        Path configPath = metaDirectory.resolve(CONFIG_FILE);
        Properties props = readProperties(configPath);
        String currentBranch = props.getProperty("currentBranch", "main");
        String pendingMerge = props.getProperty("pendingMergeBranch", "");
        if (pendingMerge.isBlank()) {
            pendingMerge = null;
        }

        int trackedCount = parseInt(props.getProperty("trackedCount"), 0);
        List<String> tracked = new ArrayList<>(trackedCount);
        for (int i = 0; i < trackedCount; i++) {
            String path = props.getProperty("tracked." + i);
            if (path != null && !path.isBlank()) {
                tracked.add(FileVersion.normalizePath(path));
            }
        }

        int timelineCount = parseInt(props.getProperty("timelineCount"), 0);
        LinkedList<String> timeline = new LinkedList<>();
        for (int i = 0; i < timelineCount; i++) {
            String commitId = props.getProperty("timeline." + i);
            if (commitId != null && !commitId.isBlank()) {
                timeline.add(commitId);
            }
        }

        return new RepoConfigData(currentBranch, tracked, timeline, pendingMerge);
    }

    public void saveBranch(Branch branch) throws BacktrackException {
        Properties props = new Properties();
        props.setProperty("name", branch.getName());
        props.setProperty("headCommitId", branch.getHeadCommitId().orElse(""));
        List<String> commitIds = branch.getCommitIds();
        props.setProperty("commitCount", String.valueOf(commitIds.size()));
        for (int i = 0; i < commitIds.size(); i++) {
            props.setProperty("commit." + i, commitIds.get(i));
        }
        writeProperties(branchesDirectory.resolve(encodeBranchFilename(branch.getName())),
                props, "BACKTRACK branch pointer");
    }

    public void deleteBranchFile(String branchName) throws BacktrackException {
        try {
            Files.deleteIfExists(branchesDirectory.resolve(encodeBranchFilename(branchName)));
        } catch (IOException e) {
            throw new BacktrackException(BacktrackException.ErrorCode.IO_ERROR,
                    "Failed to delete branch metadata for '" + branchName + "': " + e.getMessage(), e);
        }
    }

    public Map<String, Branch> loadBranches() throws BacktrackException {
        Map<String, Branch> branches = new HashMap<>();
        if (!Files.isDirectory(branchesDirectory)) {
            return branches;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(branchesDirectory, "*.properties")) {
            for (Path file : stream) {
                Properties props = readProperties(file);
                String name = props.getProperty("name");
                if (name == null || name.isBlank()) {
                    continue;
                }
                String headId = props.getProperty("headCommitId", "");
                if (headId.isBlank()) {
                    headId = null;
                }
                int count = parseInt(props.getProperty("commitCount"), 0);
                List<String> commitIds = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    String cid = props.getProperty("commit." + i);
                    if (cid != null && !cid.isBlank()) {
                        commitIds.add(cid);
                    }
                }
                branches.put(name, new Branch(name, headId, commitIds));
            }
        } catch (IOException e) {
            throw new BacktrackException(BacktrackException.ErrorCode.IO_ERROR,
                    "Failed to read branch metadata: " + e.getMessage(), e);
        }
        return branches;
    }

    public void saveCommit(Commit commit) throws BacktrackException {
        try {
            Path commitDir = commitsDirectory.resolve(commit.getId());
            Files.createDirectories(commitDir);

            Properties props = new Properties();
            props.setProperty("id", commit.getId());
            props.setProperty("message", commit.getMessage());
            props.setProperty("timestamp", commit.getTimestamp().toString());
            props.setProperty("parentId", commit.getParentId().orElse(""));
            props.setProperty("mergeParentId", commit.getMergeParentId().orElse(""));
            props.setProperty("branchName", commit.getBranchName());

            HealthReport report = commit.getHealthReport();
            props.setProperty("healthScore", String.valueOf(report.getScore()));
            List<HealthWarning> warnings = report.getWarnings();
            props.setProperty("warningCount", String.valueOf(warnings.size()));
            for (int i = 0; i < warnings.size(); i++) {
                HealthWarning w = warnings.get(i);
                props.setProperty("warning." + i + ".rule", w.getRuleName());
                props.setProperty("warning." + i + ".file", w.getFilePath().orElse(""));
                props.setProperty("warning." + i + ".line", String.valueOf(w.getLineNumber()));
                props.setProperty("warning." + i + ".penalty", String.valueOf(w.getPenalty()));
                props.setProperty("warning." + i + ".message", w.getMessage());
            }

            List<Map.Entry<String, FileVersion>> entries = new ArrayList<>(commit.getSnapshot().getFiles().entrySet());
            props.setProperty("fileCount", String.valueOf(entries.size()));
            for (int i = 0; i < entries.size(); i++) {
                FileVersion fv = entries.get(i).getValue();
                props.setProperty("file." + i + ".path", fv.getRelativePath());
                props.setProperty("file." + i + ".hash", fv.getContentHash());
                Path blobPath = objectsDirectory.resolve(fv.getContentHash() + ".dat");
                if (!Files.exists(blobPath)) {
                    Files.writeString(blobPath, fv.getContent(), StandardCharsets.UTF_8);
                }
            }

            writeProperties(commitDir.resolve("meta.properties"), props, "BACKTRACK commit metadata");
        } catch (IOException e) {
            throw new BacktrackException(BacktrackException.ErrorCode.IO_ERROR,
                    "Failed to persist commit " + commit.getShortId() + ": " + e.getMessage(), e);
        }
    }

    public Map<String, Commit> loadCommits() throws BacktrackException {
        Map<String, Commit> commits = new HashMap<>();
        if (!Files.isDirectory(commitsDirectory)) {
            return commits;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(commitsDirectory)) {
            for (Path commitDir : stream) {
                if (!Files.isDirectory(commitDir)) {
                    continue;
                }
                Path metaFile = commitDir.resolve("meta.properties");
                if (!Files.isRegularFile(metaFile)) {
                    continue;
                }
                Commit commit = loadSingleCommit(metaFile);
                commits.put(commit.getId(), commit);
            }
        } catch (IOException e) {
            throw new BacktrackException(BacktrackException.ErrorCode.IO_ERROR,
                    "Failed to load commits: " + e.getMessage(), e);
        }
        return commits;
    }

    private Commit loadSingleCommit(Path metaFile) throws BacktrackException, IOException {
        Properties props = readProperties(metaFile);
        String id = props.getProperty("id");
        String message = props.getProperty("message", "");
        Instant timestamp = Instant.parse(props.getProperty("timestamp"));
        String parentId = blankToNull(props.getProperty("parentId"));
        String mergeParentId = blankToNull(props.getProperty("mergeParentId"));
        String branchName = props.getProperty("branchName", "main");

        int score = parseInt(props.getProperty("healthScore"), 100);
        int warningCount = parseInt(props.getProperty("warningCount"), 0);
        List<HealthWarning> warnings = new ArrayList<>(warningCount);
        for (int i = 0; i < warningCount; i++) {
            String rule = props.getProperty("warning." + i + ".rule", "HealthRule");
            String file = blankToNull(props.getProperty("warning." + i + ".file"));
            int line = parseInt(props.getProperty("warning." + i + ".line"), -1);
            int penalty = parseInt(props.getProperty("warning." + i + ".penalty"), 0);
            String wMsg = props.getProperty("warning." + i + ".message", "");
            warnings.add(new HealthWarning(rule, file, line, wMsg, penalty));
        }
        HealthReport report = new HealthReport(score, warnings);

        int fileCount = parseInt(props.getProperty("fileCount"), 0);
        Map<String, FileVersion> fileMap = new HashMap<>();
        for (int i = 0; i < fileCount; i++) {
            String path = props.getProperty("file." + i + ".path");
            String hash = props.getProperty("file." + i + ".hash");
            if (path == null || hash == null) {
                continue;
            }
            Path blobPath = objectsDirectory.resolve(hash + ".dat");
            if (!Files.isRegularFile(blobPath)) {
                throw new BacktrackException(BacktrackException.ErrorCode.IO_ERROR,
                        "Missing object blob " + hash + " for file " + path);
            }
            String content = Files.readString(blobPath, StandardCharsets.UTF_8);
            fileMap.put(path, new FileVersion(path, content, hash));
        }

        return new Commit(id, message, timestamp, parentId, mergeParentId, branchName, new Snapshot(fileMap), report);
    }

    private String encodeBranchFilename(String branchName) {
        return branchName.replaceAll("[^a-zA-Z0-9._-]", "_") + ".properties";
    }

    private void writeProperties(Path target, Properties props, String comment) throws BacktrackException {
        try {
            Files.createDirectories(target.getParent());
            try (OutputStream out = Files.newOutputStream(target)) {
                props.store(out, comment);
            }
        } catch (IOException e) {
            throw new BacktrackException(BacktrackException.ErrorCode.IO_ERROR,
                    "Failed to write " + target.getFileName() + ": " + e.getMessage(), e);
        }
    }

    private Properties readProperties(Path source) throws BacktrackException {
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(source)) {
            props.load(in);
            return props;
        } catch (IOException e) {
            throw new BacktrackException(BacktrackException.ErrorCode.IO_ERROR,
                    "Failed to read " + source + ": " + e.getMessage(), e);
        }
    }

    private static int parseInt(String val, int fallback) {
        if (val == null || val.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(val.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String blankToNull(String val) {
        return (val == null || val.isBlank()) ? null : val;
    }

    public record RepoConfigData(
            String currentBranch,
            List<String> trackedFiles,
            LinkedList<String> timeline,
            String pendingMergeBranch) {
    }
}
