# BACKTRACK — Local Version Control & Commit Safety System

BACKTRACK is a lightweight, educational, object-oriented local version control tool written in Java (JDK 21) with a live **Commit Health Meter**, **LCS line-by-line diff engine**, **three-way branch merging with conflict detection**, **working-tree restoration & branch rollback**, and both a **Java Swing GUI** and a **menu-driven Console CLI**.

## Features

- **Repository Management**: Initialize or open `.backtrack/` repositories and track text/code files via `java.nio.file` and content-addressed SHA-1 storage.
- **Branching, Committing & Snapshots**: Create, switch, and delete branches; save immutable `Snapshot` / `Commit` objects identified by SHA-1 hashes (`MessageDigest`).
- **Line-by-Line LCS Diff**: `DiffEngine` uses Longest Common Subsequence dynamic programming to compare working changes or any two commits.
- **Three-Way Merge & Conflict Detection**: `MergeManager` finds the Lowest Common Ancestor (LCA) commit and performs line-level 3-way merges, emitting `<<<<<<< / ======= / >>>>>>>` conflict markers instead of silently overwriting work.
- **Rollback & Restoration**: Restore working directory files to any older commit without erasing history, or roll back a branch pointer.
- **Commit Health Meter (Strategy Pattern)**: Scores every commit out of `100` (`80–100` Safe, `50–79` Needs Attention, `<50` Risky) using extensible `HealthRule` checks:
  - `VagueMessageRule` (`-15`)
  - `TodoFixmeRule` (`-10` each, max `-20`)
  - `EmptyCatchBlockRule` (`-15` each, max `-30`)
  - `LargeDiffRule` (`-10` at 100+ lines, `-20` at 250+ lines)
  - `UnresolvedConflictRule` (`-40`)

## OOP Architecture

| Class / Interface | Responsibility | OOP Concept |
|---|---|---|
| `Repository` | Owns branches, tracked files, and commit history | Encapsulation, composition |
| `Branch` | Named pointer to a chain of commits | Encapsulation |
| `Commit` | Stores SHA-1 id, message, timestamp, parents, snapshot, health report | Immutability |
| `VersionedArtifact` / `FileVersion` / `Snapshot` | Saved content of tracked files at a point in time | Abstraction |
| `DiffEngine` | Computes LCS line-based differences | Single responsibility |
| `MergeManager` | Three-way branch merging and conflict reporting | Collaboration of objects |
| `HealthRule` | Contract for commit safety checks | Interface, polymorphism |
| `CommitHealthMeter` | Executes rules and computes score & warnings | Polymorphism, strategy pattern |
| `BacktrackException` | Custom structured errors for invalid operations | Exception handling |

## Running & Testing

### Using the included PowerShell script (`build.ps1`)
```powershell
# Compile, run all JUnit 5 tests, and verify packaging:
.\build.ps1 -Test

# Launch the Java Swing GUI:
.\build.ps1 -Run

# Launch the Console CLI:
.\build.ps1 -Cli
```

### Using Maven (if installed)
```bash
mvn test
mvn package
java -jar target/backtrack-1.0.0.jar
# Or CLI mode:
java -jar target/backtrack-1.0.0.jar --cli
```
