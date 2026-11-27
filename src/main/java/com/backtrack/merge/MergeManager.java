package com.backtrack.merge;

import com.backtrack.diff.DiffEngine;
import com.backtrack.model.Commit;
import com.backtrack.model.FileVersion;
import com.backtrack.model.Snapshot;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.TreeSet;

/**
 * Coordinates three-way merges across commits and branches using common ancestor lookup
 * and LCS-aligned line merging. Demonstrates collaboration between Repository, Commit,
 * Snapshot, FileVersion, and DiffEngine.
 */
public class MergeManager {

    private final DiffEngine diffEngine;

    public MergeManager(DiffEngine diffEngine) {
        this.diffEngine = Objects.requireNonNull(diffEngine, "diffEngine must not be null");
    }

    /**
     * Finds the closest common ancestor commit ID for two commit heads via BFS over parent links.
     */
    public String findCommonAncestorId(Map<String, Commit> commitGraph, String oursHeadId, String theirsHeadId) {
        if (oursHeadId == null || theirsHeadId == null) {
            return null;
        }
        if (oursHeadId.equals(theirsHeadId)) {
            return oursHeadId;
        }

        Map<String, Integer> oursDistances = computeAncestorDistances(commitGraph, oursHeadId);
        Map<String, Integer> theirsDistances = computeAncestorDistances(commitGraph, theirsHeadId);

        String bestId = null;
        int bestCombinedDistance = Integer.MAX_VALUE;
        for (Map.Entry<String, Integer> entry : theirsDistances.entrySet()) {
            String candidateId = entry.getKey();
            Integer oursDist = oursDistances.get(candidateId);
            if (oursDist != null) {
                int total = oursDist + entry.getValue();
                if (total < bestCombinedDistance) {
                    bestCombinedDistance = total;
                    bestId = candidateId;
                }
            }
        }
        return bestId;
    }

    private Map<String, Integer> computeAncestorDistances(Map<String, Commit> commitGraph, String startId) {
        Map<String, Integer> distances = new HashMap<>();
        Queue<String> queue = new ArrayDeque<>();
        distances.put(startId, 0);
        queue.add(startId);

        while (!queue.isEmpty()) {
            String currentId = queue.poll();
            int dist = distances.get(currentId);
            Commit commit = commitGraph.get(currentId);
            if (commit == null) {
                continue;
            }
            if (commit.getParentId().isPresent()) {
                String pId = commit.getParentId().get();
                if (!distances.containsKey(pId)) {
                    distances.put(pId, dist + 1);
                    queue.add(pId);
                }
            }
            if (commit.getMergeParentId().isPresent()) {
                String mpId = commit.getMergeParentId().get();
                if (!distances.containsKey(mpId)) {
                    distances.put(mpId, dist + 1);
                    queue.add(mpId);
                }
            }
        }
        return distances;
    }

    /**
     * Performs a three-way merge between {@code targetBranch} (ours) and {@code sourceBranch} (theirs).
     */
    public MergeResult merge(
            String targetBranch,
            String sourceBranch,
            Map<String, Commit> commitGraph,
            String oursHeadId,
            String theirsHeadId) {

        if (theirsHeadId == null) {
            Snapshot oursSnap = oursHeadId == null ? Snapshot.empty() : commitGraph.get(oursHeadId).getSnapshot();
            return new MergeResult(targetBranch, sourceBranch, null, oursSnap, List.of(), true);
        }
        if (theirsHeadId.equals(oursHeadId)) {
            Snapshot oursSnap = commitGraph.get(oursHeadId).getSnapshot();
            return new MergeResult(targetBranch, sourceBranch, oursHeadId, oursSnap, List.of(), true);
        }

        String lcaId = findCommonAncestorId(commitGraph, oursHeadId, theirsHeadId);
        if (lcaId != null && lcaId.equals(theirsHeadId)) {
            Snapshot oursSnap = commitGraph.get(oursHeadId).getSnapshot();
            return new MergeResult(targetBranch, sourceBranch, lcaId, oursSnap, List.of(), true);
        }

        Snapshot baseSnapshot = (lcaId != null && commitGraph.containsKey(lcaId))
                ? commitGraph.get(lcaId).getSnapshot()
                : Snapshot.empty();
        Snapshot oursSnapshot = (oursHeadId != null && commitGraph.containsKey(oursHeadId))
                ? commitGraph.get(oursHeadId).getSnapshot()
                : Snapshot.empty();
        Snapshot theirsSnapshot = commitGraph.get(theirsHeadId).getSnapshot();

        Set<String> allPaths = new TreeSet<>();
        allPaths.addAll(baseSnapshot.getFilePaths());
        allPaths.addAll(oursSnapshot.getFilePaths());
        allPaths.addAll(theirsSnapshot.getFilePaths());

        Map<String, FileVersion> mergedFiles = new HashMap<>();
        List<MergeConflict> conflicts = new ArrayList<>();

        for (String path : allPaths) {
            FileVersion baseFile = baseSnapshot.getFile(path).orElse(null);
            FileVersion oursFile = oursSnapshot.getFile(path).orElse(null);
            FileVersion theirsFile = theirsSnapshot.getFile(path).orElse(null);

            mergeSingleFile(path, targetBranch, sourceBranch, baseFile, oursFile, theirsFile, mergedFiles, conflicts);
        }

        return new MergeResult(
                targetBranch,
                sourceBranch,
                lcaId,
                new Snapshot(mergedFiles),
                conflicts,
                false);
    }

    private void mergeSingleFile(
            String path,
            String targetBranch,
            String sourceBranch,
            FileVersion base,
            FileVersion ours,
            FileVersion theirs,
            Map<String, FileVersion> mergedFiles,
            List<MergeConflict> conflicts) {

        // Case 1: Both branches agree identically (including both deleted).
        if (sameContent(ours, theirs)) {
            if (ours != null) {
                mergedFiles.put(path, ours);
            }
            return;
        }

        // Case 2: Ours unchanged relative to base -> accept theirs (including deletion).
        if (sameContent(base, ours)) {
            if (theirs != null) {
                mergedFiles.put(path, theirs);
            }
            return;
        }

        // Case 3: Theirs unchanged relative to base -> keep ours (including deletion).
        if (sameContent(base, theirs)) {
            if (ours != null) {
                mergedFiles.put(path, ours);
            }
            return;
        }

        // Case 4: Delete vs Modify conflict.
        if (ours == null || theirs == null) {
            String oursText = ours == null ? "<deleted in " + targetBranch + ">" : ours.getContent();
            String theirsText = theirs == null ? "<deleted in " + sourceBranch + ">" : theirs.getContent();
            String marked = buildConflictBlock(targetBranch, sourceBranch, List.of(oursText), List.of(theirsText));
            mergedFiles.put(path, new FileVersion(path, marked));
            conflicts.add(new MergeConflict(path, "Modify/delete conflict between branches", marked));
            return;
        }

        // Case 5: Both branches modified (or independently added) the file -> three-way line merge.
        List<String> baseLines = base == null ? List.of() : base.getLines();
        LineMergeOutcome outcome = mergeLines(
                baseLines, ours.getLines(), theirs.getLines(), targetBranch, sourceBranch);

        String mergedContent = String.join("\n", outcome.lines);
        mergedFiles.put(path, new FileVersion(path, mergedContent));
        if (outcome.conflictCount > 0) {
            conflicts.add(new MergeConflict(
                    path,
                    outcome.conflictCount + " overlapping edit region(s)",
                    mergedContent));
        }
    }

    private boolean sameContent(FileVersion a, FileVersion b) {
        if (a == null && b == null) {
            return true;
        }
        if (a == null || b == null) {
            return false;
        }
        return a.getContentHash().equals(b.getContentHash());
    }

    private LineMergeOutcome mergeLines(
            List<String> base,
            List<String> ours,
            List<String> theirs,
            String targetBranch,
            String sourceBranch) {

        int[] oursMap = diffEngine.computeLcsMapping(base, ours);
        int[] theirsMap = diffEngine.computeLcsMapping(base, theirs);

        List<String> merged = new ArrayList<>();
        int conflictCount = 0;

        int prevB = -1;
        int prevO = -1;
        int prevT = -1;

        for (int b = 0; b <= base.size(); b++) {
            boolean isSync = (b == base.size()) || (oursMap[b] != -1 && theirsMap[b] != -1);
            if (!isSync) {
                continue;
            }

            int nextO = (b == base.size()) ? ours.size() : oursMap[b];
            int nextT = (b == base.size()) ? theirs.size() : theirsMap[b];

            List<String> baseHunk = base.subList(prevB + 1, b);
            List<String> oursHunk = ours.subList(prevO + 1, nextO);
            List<String> theirsHunk = theirs.subList(prevT + 1, nextT);

            if (oursHunk.equals(baseHunk) && theirsHunk.equals(baseHunk)) {
                merged.addAll(baseHunk);
            } else if (oursHunk.equals(baseHunk)) {
                merged.addAll(theirsHunk);
            } else if (theirsHunk.equals(baseHunk)) {
                merged.addAll(oursHunk);
            } else if (oursHunk.equals(theirsHunk)) {
                merged.addAll(oursHunk);
            } else {
                conflictCount++;
                merged.add("<<<<<<< " + targetBranch);
                merged.addAll(oursHunk);
                merged.add("=======");
                merged.addAll(theirsHunk);
                merged.add(">>>>>>> " + sourceBranch);
            }

            if (b < base.size()) {
                merged.add(base.get(b));
            }

            prevB = b;
            prevO = nextO;
            prevT = nextT;
        }

        return new LineMergeOutcome(merged, conflictCount);
    }

    private String buildConflictBlock(
            String targetBranch, String sourceBranch, List<String> oursLines, List<String> theirsLines) {
        List<String> lines = new ArrayList<>();
        lines.add("<<<<<<< " + targetBranch);
        lines.addAll(oursLines);
        lines.add("=======");
        lines.addAll(theirsLines);
        lines.add(">>>>>>> " + sourceBranch);
        return String.join("\n", lines);
    }

    private record LineMergeOutcome(List<String> lines, int conflictCount) {
    }
}
