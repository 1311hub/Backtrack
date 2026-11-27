package com.backtrack.diff;

import com.backtrack.model.FileVersion;
import com.backtrack.model.Snapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Single-responsibility diff engine using Longest Common Subsequence (LCS)
 * to compute minimal line-by-line differences between file versions and snapshots.
 */
public class DiffEngine {

    /**
     * Computes LCS-based diff lines between two lists of lines.
     */
    public List<DiffLine> diffLines(List<String> oldLines, List<String> newLines) {
        List<String> left = oldLines == null ? Collections.emptyList() : oldLines;
        List<String> right = newLines == null ? Collections.emptyList() : newLines;

        int m = left.size();
        int n = right.size();

        // Trim common prefix and suffix to keep the DP table compact on large files.
        int prefix = 0;
        while (prefix < m && prefix < n && left.get(prefix).equals(right.get(prefix))) {
            prefix++;
        }

        int suffix = 0;
        while (suffix < (m - prefix) && suffix < (n - prefix)
                && left.get(m - 1 - suffix).equals(right.get(n - 1 - suffix))) {
            suffix++;
        }

        List<DiffLine> result = new ArrayList<>(Math.max(m, n));
        for (int k = 0; k < prefix; k++) {
            result.add(new DiffLine(DiffLine.Type.CONTEXT, k + 1, k + 1, left.get(k)));
        }

        int midM = m - prefix - suffix;
        int midN = n - prefix - suffix;

        if (midM > 0 || midN > 0) {
            int[][] dp = new int[midM + 1][midN + 1];
            for (int i = midM - 1; i >= 0; i--) {
                String lLine = left.get(prefix + i);
                for (int j = midN - 1; j >= 0; j--) {
                    if (lLine.equals(right.get(prefix + j))) {
                        dp[i][j] = dp[i + 1][j + 1] + 1;
                    } else {
                        dp[i][j] = Math.max(dp[i + 1][j], dp[i][j + 1]);
                    }
                }
            }

            int i = 0;
            int j = 0;
            while (i < midM || j < midN) {
                if (i < midM && j < midN && left.get(prefix + i).equals(right.get(prefix + j))) {
                    result.add(new DiffLine(
                            DiffLine.Type.CONTEXT,
                            prefix + i + 1,
                            prefix + j + 1,
                            left.get(prefix + i)));
                    i++;
                    j++;
                } else if (i < midM && (j == midN || dp[i + 1][j] >= dp[i][j + 1])) {
                    result.add(new DiffLine(
                            DiffLine.Type.REMOVED,
                            prefix + i + 1,
                            -1,
                            left.get(prefix + i)));
                    i++;
                } else {
                    result.add(new DiffLine(
                            DiffLine.Type.ADDED,
                            -1,
                            prefix + j + 1,
                            right.get(prefix + j)));
                    j++;
                }
            }
        }

        for (int k = 0; k < suffix; k++) {
            int oldIdx = m - suffix + k;
            int newIdx = n - suffix + k;
            result.add(new DiffLine(DiffLine.Type.CONTEXT, oldIdx + 1, newIdx + 1, left.get(oldIdx)));
        }

        return Collections.unmodifiableList(result);
    }

    /**
     * Computes LCS matched line index pairs (oldIndex -> newIndex) between two line lists.
     * Used by the three-way merge engine to align base lines with branch versions.
     */
    public int[] computeLcsMapping(List<String> baseLines, List<String> targetLines) {
        int m = baseLines.size();
        int n = targetLines.size();
        int[] mapping = new int[m];
        for (int i = 0; i < m; i++) {
            mapping[i] = -1;
        }
        if (m == 0 || n == 0) {
            return mapping;
        }

        int[][] dp = new int[m + 1][n + 1];
        for (int i = m - 1; i >= 0; i--) {
            String baseLine = baseLines.get(i);
            for (int j = n - 1; j >= 0; j--) {
                if (baseLine.equals(targetLines.get(j))) {
                    dp[i][j] = dp[i + 1][j + 1] + 1;
                } else {
                    dp[i][j] = Math.max(dp[i + 1][j], dp[i][j + 1]);
                }
            }
        }

        int i = 0;
        int j = 0;
        while (i < m && j < n) {
            if (baseLines.get(i).equals(targetLines.get(j))) {
                mapping[i] = j;
                i++;
                j++;
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                i++;
            } else {
                j++;
            }
        }
        return mapping;
    }

    /**
     * Computes a FileDiff for a single file path across two optional FileVersions.
     */
    public FileDiff diffFile(String filePath, FileVersion oldVersion, FileVersion newVersion) {
        if (oldVersion == null && newVersion == null) {
            return new FileDiff(filePath, FileDiff.Status.UNCHANGED, Collections.emptyList());
        }
        if (oldVersion == null) {
            List<DiffLine> lines = diffLines(Collections.emptyList(), newVersion.getLines());
            return new FileDiff(filePath, FileDiff.Status.ADDED, lines);
        }
        if (newVersion == null) {
            List<DiffLine> lines = diffLines(oldVersion.getLines(), Collections.emptyList());
            return new FileDiff(filePath, FileDiff.Status.DELETED, lines);
        }
        if (oldVersion.getContentHash().equals(newVersion.getContentHash())) {
            List<DiffLine> context = new ArrayList<>(oldVersion.getLineCount());
            List<String> raw = oldVersion.getLines();
            for (int idx = 0; idx < raw.size(); idx++) {
                context.add(new DiffLine(DiffLine.Type.CONTEXT, idx + 1, idx + 1, raw.get(idx)));
            }
            return new FileDiff(filePath, FileDiff.Status.UNCHANGED, context);
        }
        List<DiffLine> lines = diffLines(oldVersion.getLines(), newVersion.getLines());
        return new FileDiff(filePath, FileDiff.Status.MODIFIED, lines);
    }

    /**
     * Computes diffs for all files across two snapshots, sorted alphabetically by path.
     */
    public List<FileDiff> diffSnapshots(Snapshot oldSnapshot, Snapshot newSnapshot) {
        Snapshot left = oldSnapshot == null ? Snapshot.empty() : oldSnapshot;
        Snapshot right = newSnapshot == null ? Snapshot.empty() : newSnapshot;

        Set<String> allPaths = new TreeSet<>();
        allPaths.addAll(left.getFilePaths());
        allPaths.addAll(right.getFilePaths());

        List<FileDiff> diffs = new ArrayList<>();
        for (String path : allPaths) {
            Optional<FileVersion> oldVer = left.getFile(path);
            Optional<FileVersion> newVer = right.getFile(path);
            diffs.add(diffFile(path, oldVer.orElse(null), newVer.orElse(null)));
        }
        return Collections.unmodifiableList(diffs);
    }
}
