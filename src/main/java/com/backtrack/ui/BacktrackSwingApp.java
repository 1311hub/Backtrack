package com.backtrack.ui;

import com.backtrack.core.Repository;
import com.backtrack.diff.DiffLine;
import com.backtrack.diff.FileDiff;
import com.backtrack.exception.BacktrackException;
import com.backtrack.health.HealthRating;
import com.backtrack.health.HealthReport;
import com.backtrack.health.HealthWarning;
import com.backtrack.merge.MergeConflict;
import com.backtrack.merge.MergeResult;
import com.backtrack.model.Branch;
import com.backtrack.model.Commit;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JTextPane;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.text.BadLocationException;
import javax.swing.text.Style;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Interactive Java Swing workspace for BACKTRACK:
 * visually demonstrates repositories, tracking, branching, LCS line diffs,
 * three-way merge conflict detection, rollback, and the live Commit Health Meter.
 */
public class BacktrackSwingApp extends JFrame {
    private static final Color BG_SURFACE = new Color(248, 250, 252);
    private static final Color BG_PANEL = Color.WHITE;
    private static final Color BORDER_MUTED = new Color(220, 226, 234);
    private static final Color ACCENT_PRIMARY = new Color(30, 64, 175);

    private Repository repository;
    private boolean updatingUi;

    // Header controls
    private final JLabel repoPathLabel = new JLabel("No repository open");
    private final JComboBox<String> branchComboBox = new JComboBox<>();
    private final JButton newBranchBtn = new JButton("+ Branch");
    private final JButton mergeBranchBtn = new JButton("Merge...");
    private final JButton deleteBranchBtn = new JButton("Delete Branch");

    // Left file list
    private final DefaultListModel<FileListItem> fileListModel = new DefaultListModel<>();
    private final JList<FileListItem> fileList = new JList<>(fileListModel);
    private final JButton trackSelectedBtn = new JButton("Track");
    private final JButton trackAllBtn = new JButton("Track All");
    private final JButton untrackBtn = new JButton("Untrack");
    private final JButton newFileBtn = new JButton("+ New File");
    private final JButton refreshBtn = new JButton("Refresh");

    // Center tabbed workspace
    private final JTabbedPane centerTabs = new JTabbedPane();
    private final JTextPane workingDiffPane = new JTextPane();
    private final JTextArea fileEditorArea = new JTextArea();
    private final JLabel editorFileLabel = new JLabel("Select a file to edit");
    private final JButton saveEditorBtn = new JButton("Save File Changes");

    // History tab
    private final DefaultTableModel historyTableModel = new DefaultTableModel(
            new Object[]{"ID", "Branch", "Message", "Timestamp", "Health"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable historyTable = new JTable(historyTableModel);
    private final JTextPane commitDetailDiffPane = new JTextPane();
    private final JTextArea commitHealthDetailArea = new JTextArea();
    private final JButton restoreCommitBtn = new JButton("Restore Working Files");
    private final JButton rollbackCommitBtn = new JButton("Rollback Branch Here");
    private final JButton compareCommitsBtn = new JButton("Compare Two Commits...");

    // Commit & Health Meter panel
    private final JTextField commitMessageField = new JTextField();
    private final JProgressBar healthProgressBar = new JProgressBar(0, 100);
    private final JLabel healthScoreBadge = new JLabel("100/100 (Safe)", SwingConstants.CENTER);
    private final DefaultListModel<String> warningListModel = new DefaultListModel<>();
    private final JList<String> warningList = new JList<>(warningListModel);
    private final JButton evaluateHealthBtn = new JButton("Re-evaluate");
    private final JButton commitBtn = new JButton("Commit Snapshot");
    private final JLabel statusBarLabel = new JLabel("Ready. Initialize, open, or create a sample repository to begin.");

    private final List<Commit> displayedCommits = new ArrayList<>();

    public BacktrackSwingApp(Path initialRepoPath) {
        super("BACKTRACK — Local Version Control & Commit Safety System");
        configureLookAndFeel();
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1240, 800);
        setMinimumSize(new Dimension(1020, 660));
        setLocationRelativeTo(null);

        buildLayout();
        wireEvents();

        if (initialRepoPath != null && Repository.isRepository(initialRepoPath)) {
            openRepository(initialRepoPath);
        } else {
            refreshUiState();
        }
    }

    private void configureLookAndFeel() {
        try {
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void buildLayout() {
        JPanel root = new JPanel(new BorderLayout(8, 8));
        root.setBackground(BG_SURFACE);
        root.setBorder(new EmptyBorder(8, 8, 8, 8));
        setContentPane(root);

        root.add(buildTopToolbar(), BorderLayout.NORTH);

        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, buildFileSidebar(), buildCenterWorkspace());
        mainSplit.setDividerLocation(290);
        mainSplit.setResizeWeight(0.22);

        JSplitPane verticalSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, mainSplit, buildCommitHealthPanel());
        verticalSplit.setDividerLocation(490);
        verticalSplit.setResizeWeight(0.72);

        root.add(verticalSplit, BorderLayout.CENTER);

        JPanel statusBar = new JPanel(new BorderLayout());
        statusBar.setBackground(BG_PANEL);
        statusBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_MUTED),
                new EmptyBorder(4, 8, 4, 8)));
        statusBarLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        statusBar.add(statusBarLabel, BorderLayout.CENTER);
        root.add(statusBar, BorderLayout.SOUTH);
    }

    private JPanel buildTopToolbar() {
        JPanel bar = new JPanel(new BorderLayout(10, 6));
        bar.setBackground(BG_PANEL);
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_MUTED),
                new EmptyBorder(8, 10, 8, 10)));

        JPanel leftActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        leftActions.setOpaque(false);
        JButton initBtn = new JButton("Init Repo...");
        JButton openBtn = new JButton("Open Repo...");
        JButton sampleBtn = new JButton("Create Sample Lab Repo...");
        initBtn.addActionListener(e -> onInitRepo());
        openBtn.addActionListener(e -> onOpenRepo());
        sampleBtn.addActionListener(e -> onCreateSampleRepo());

        leftActions.add(initBtn);
        leftActions.add(openBtn);
        leftActions.add(sampleBtn);

        repoPathLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
        repoPathLabel.setForeground(ACCENT_PRIMARY);
        leftActions.add(repoPathLabel);

        JPanel rightBranchControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        rightBranchControls.setOpaque(false);
        rightBranchControls.add(new JLabel("Branch:"));
        branchComboBox.setPreferredSize(new Dimension(150, 26));
        rightBranchControls.add(branchComboBox);
        rightBranchControls.add(newBranchBtn);
        rightBranchControls.add(mergeBranchBtn);
        rightBranchControls.add(deleteBranchBtn);

        bar.add(leftActions, BorderLayout.WEST);
        bar.add(rightBranchControls, BorderLayout.EAST);
        return bar;
    }

    private JPanel buildFileSidebar() {
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.setBackground(BG_PANEL);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_MUTED),
                new EmptyBorder(8, 8, 8, 8)));

        JLabel title = new JLabel("Repository Files & Status");
        title.setFont(new Font("SansSerif", Font.BOLD, 13));
        panel.add(title, BorderLayout.NORTH);

        fileList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        fileList.setCellRenderer(new FileListCellRenderer());
        panel.add(new JScrollPane(fileList), BorderLayout.CENTER);

        JPanel btnGrid = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        btnGrid.setOpaque(false);
        btnGrid.add(trackSelectedBtn);
        btnGrid.add(trackAllBtn);
        btnGrid.add(untrackBtn);
        btnGrid.add(newFileBtn);
        btnGrid.add(refreshBtn);
        panel.add(btnGrid, BorderLayout.SOUTH);
        return panel;
    }

    private JTabbedPane buildCenterWorkspace() {
        // Tab 1: Working Diff
        workingDiffPane.setEditable(false);
        workingDiffPane.setFont(new Font("Monospaced", Font.PLAIN, 13));
        centerTabs.addTab("Line Diff (HEAD vs Working)", new JScrollPane(workingDiffPane));

        // Tab 2: Built-in File Editor
        JPanel editorPanel = new JPanel(new BorderLayout(6, 6));
        editorPanel.setBackground(BG_PANEL);
        editorPanel.setBorder(new EmptyBorder(6, 6, 6, 6));
        JPanel editorTop = new JPanel(new BorderLayout());
        editorTop.setOpaque(false);
        editorFileLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
        editorTop.add(editorFileLabel, BorderLayout.WEST);
        editorTop.add(saveEditorBtn, BorderLayout.EAST);
        fileEditorArea.setFont(new Font("Monospaced", Font.PLAIN, 13));
        editorPanel.add(editorTop, BorderLayout.NORTH);
        editorPanel.add(new JScrollPane(fileEditorArea), BorderLayout.CENTER);
        centerTabs.addTab("File Editor", editorPanel);

        // Tab 3: Commit History & Rollback
        JPanel historyPanel = new JPanel(new BorderLayout(6, 6));
        historyPanel.setBackground(BG_PANEL);
        historyPanel.setBorder(new EmptyBorder(6, 6, 6, 6));

        historyTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        historyTable.setRowHeight(24);
        historyTable.getColumnModel().getColumn(0).setPreferredWidth(75);
        historyTable.getColumnModel().getColumn(1).setPreferredWidth(90);
        historyTable.getColumnModel().getColumn(2).setPreferredWidth(260);
        historyTable.getColumnModel().getColumn(3).setPreferredWidth(145);
        historyTable.getColumnModel().getColumn(4).setPreferredWidth(135);
        historyTable.getColumnModel().getColumn(4).setCellRenderer(new HealthTableCellRenderer());

        JPanel historyActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        historyActions.setOpaque(false);
        historyActions.add(restoreCommitBtn);
        historyActions.add(rollbackCommitBtn);
        historyActions.add(compareCommitsBtn);

        commitDetailDiffPane.setEditable(false);
        commitDetailDiffPane.setFont(new Font("Monospaced", Font.PLAIN, 12));
        commitHealthDetailArea.setEditable(false);
        commitHealthDetailArea.setFont(new Font("SansSerif", Font.PLAIN, 12));
        commitHealthDetailArea.setBackground(new Color(249, 250, 251));

        JSplitPane detailSplit = new JSplitPane(
                JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(commitDetailDiffPane),
                new JScrollPane(commitHealthDetailArea));
        detailSplit.setResizeWeight(0.65);

        JSplitPane historySplit = new JSplitPane(
                JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(historyTable),
                detailSplit);
        historySplit.setDividerLocation(180);
        historySplit.setResizeWeight(0.45);

        historyPanel.add(historyActions, BorderLayout.NORTH);
        historyPanel.add(historySplit, BorderLayout.CENTER);
        centerTabs.addTab("Commit History & Rollback", historyPanel);

        return centerTabs;
    }

    private JPanel buildCommitHealthPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(BG_PANEL);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_MUTED),
                new EmptyBorder(8, 10, 8, 10)));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(3, 4, 3, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // Row 0: Commit message + commit button
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0;
        JLabel msgLabel = new JLabel("Commit Message:");
        msgLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
        panel.add(msgLabel, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        commitMessageField.setFont(new Font("SansSerif", Font.PLAIN, 13));
        panel.add(commitMessageField, gbc);

        gbc.gridx = 2;
        gbc.weightx = 0;
        panel.add(evaluateHealthBtn, gbc);

        gbc.gridx = 3;
        commitBtn.setBackground(ACCENT_PRIMARY);
        commitBtn.setForeground(Color.WHITE);
        commitBtn.setFont(new Font("SansSerif", Font.BOLD, 12));
        panel.add(commitBtn, gbc);

        // Row 1: Visual Commit Health Meter bar + badge
        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0;
        JLabel meterLabel = new JLabel("Commit Health Meter:");
        meterLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
        panel.add(meterLabel, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        healthProgressBar.setStringPainted(true);
        healthProgressBar.setPreferredSize(new Dimension(260, 22));
        panel.add(healthProgressBar, gbc);

        gbc.gridx = 2;
        gbc.gridwidth = 2;
        gbc.weightx = 0;
        healthScoreBadge.setOpaque(true);
        healthScoreBadge.setFont(new Font("SansSerif", Font.BOLD, 12));
        healthScoreBadge.setBorder(new EmptyBorder(4, 10, 4, 10));
        panel.add(healthScoreBadge, gbc);

        // Row 2: Health warnings list
        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 4;
        gbc.weightx = 1.0;
        gbc.weighty = 1.0;
        gbc.fill = GridBagConstraints.BOTH;
        warningList.setFont(new Font("SansSerif", Font.PLAIN, 12));
        JScrollPane warnScroll = new JScrollPane(warningList);
        warnScroll.setPreferredSize(new Dimension(400, 95));
        panel.add(warnScroll, gbc);

        return panel;
    }

    private void wireEvents() {
        branchComboBox.addActionListener(e -> {
            if (updatingUi || repository == null) return;
            String selected = (String) branchComboBox.getSelectedItem();
            if (selected != null && !selected.equals(repository.getCurrentBranchName())) {
                onSwitchBranch(selected);
            }
        });

        newBranchBtn.addActionListener(e -> onCreateBranch());
        mergeBranchBtn.addActionListener(e -> onMergeBranch());
        deleteBranchBtn.addActionListener(e -> onDeleteBranch());

        trackSelectedBtn.addActionListener(e -> onTrackSelected());
        trackAllBtn.addActionListener(e -> onTrackAll());
        untrackBtn.addActionListener(e -> onUntrackSelected());
        newFileBtn.addActionListener(e -> onCreateNewFile());
        refreshBtn.addActionListener(e -> refreshUiState());

        fileList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                onFileSelected();
            }
        });

        saveEditorBtn.addActionListener(e -> onSaveEditorFile());
        evaluateHealthBtn.addActionListener(e -> updateLiveHealthMeter());
        commitBtn.addActionListener(e -> onCommit());

        commitMessageField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                updateLiveHealthMeter();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                updateLiveHealthMeter();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                updateLiveHealthMeter();
            }
        });

        historyTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                onCommitRowSelected();
            }
        });

        restoreCommitBtn.addActionListener(e -> onRestoreCommit());
        rollbackCommitBtn.addActionListener(e -> onRollbackCommit());
        compareCommitsBtn.addActionListener(e -> onCompareTwoCommits());
    }

    private void onInitRepo() {
        Path chosen = chooseDirectory("Choose Directory to Initialize BACKTRACK Repository");
        if (chosen == null) return;
        try {
            repository = Repository.init(chosen);
            setStatus("Initialized new BACKTRACK repository at " + repository.getRootDirectory());
            refreshUiState();
        } catch (BacktrackException ex) {
            showError(ex.getMessage());
        }
    }

    private void onOpenRepo() {
        Path chosen = chooseDirectory("Open Existing BACKTRACK Repository");
        if (chosen == null) return;
        openRepository(chosen);
    }

    private void openRepository(Path chosen) {
        try {
            repository = Repository.open(chosen);
            setStatus("Opened repository: " + repository.getRootDirectory());
            refreshUiState();
        } catch (BacktrackException ex) {
            showError(ex.getMessage());
        }
    }

    private void onCreateSampleRepo() {
        Path chosen = chooseDirectory("Choose Empty Folder for Sample Lab Repository");
        if (chosen == null) return;
        try {
            if (Repository.isRepository(chosen)) {
                showError("Selected directory already contains a BACKTRACK repository.");
                return;
            }
            Repository demo = Repository.init(chosen);
            Path calcFile = chosen.resolve("Calculator.java");
            Path readmeFile = chosen.resolve("README.txt");
            Files.writeString(calcFile, """
                    public class Calculator {
                        public int add(int a, int b) {
                            return a + b;
                        }

                        public int multiply(int a, int b) {
                            return a * b;
                        }
                    }
                    """, StandardCharsets.UTF_8);
            Files.writeString(readmeFile, "Java Lab 1: Calculator Module\nVersion 1.0\n", StandardCharsets.UTF_8);
            demo.trackAllFiles();
            demo.commit("Add initial Calculator implementation and lab README");

            // Create feature branch with a second commit
            demo.createBranch("feature-division");
            demo.switchBranch("feature-division");
            Files.writeString(calcFile, """
                    public class Calculator {
                        public int add(int a, int b) {
                            return a + b;
                        }

                        public int multiply(int a, int b) {
                            return a * b;
                        }

                        public double divide(int a, int b) {
                            // TODO: add zero check before division
                            try {
                                return (double) a / b;
                            } catch (ArithmeticException ex) {
                            }
                            return 0;
                        }
                    }
                    """, StandardCharsets.UTF_8);
            demo.commit("Add divide helper on feature branch");

            // Switch back to main and make a non-conflicting README update
            demo.switchBranch("main");
            Files.writeString(readmeFile, "Java Lab 1: Calculator Module\nVersion 1.1 - Added usage notes\n",
                    StandardCharsets.UTF_8);
            demo.commit("Document lab usage notes on main branch");

            repository = demo;
            setStatus("Created sample repository with 'main' and 'feature-division' branches at " + chosen);
            refreshUiState();
        } catch (Exception ex) {
            showError("Failed to create sample repository: " + ex.getMessage());
        }
    }

    private Path chooseDirectory(String title) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        int result = chooser.showOpenDialog(this);
        if (result == JFileChooser.APPROVE_OPTION && chooser.getSelectedFile() != null) {
            return chooser.getSelectedFile().toPath();
        }
        return null;
    }

    private void onCreateBranch() {
        if (repository == null) return;
        String name = JOptionPane.showInputDialog(this, "Enter new branch name:", "Create Branch",
                JOptionPane.PLAIN_MESSAGE);
        if (name == null || name.isBlank()) return;
        try {
            repository.createBranch(name.trim());
            int switchNow = JOptionPane.showConfirmDialog(this,
                    "Branch '" + name.trim() + "' created. Switch to it now?",
                    "Switch Branch", JOptionPane.YES_NO_OPTION);
            if (switchNow == JOptionPane.YES_OPTION) {
                repository.switchBranch(name.trim());
            }
            setStatus("Created branch '" + name.trim() + "'.");
            refreshUiState();
        } catch (BacktrackException ex) {
            showError(ex.getMessage());
        }
    }

    private void onSwitchBranch(String targetBranch) {
        try {
            repository.switchBranch(targetBranch);
            setStatus("Switched to branch '" + targetBranch + "'.");
            refreshUiState();
        } catch (BacktrackException ex) {
            if (ex.getErrorCode() == BacktrackException.ErrorCode.INVALID_OPERATION) {
                int confirm = JOptionPane.showConfirmDialog(this,
                        ex.getMessage() + "\n\nDiscard uncommitted changes and switch anyway?",
                        "Uncommitted Changes", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (confirm == JOptionPane.YES_OPTION) {
                    try {
                        repository.switchBranch(targetBranch, true);
                        setStatus("Switched to branch '" + targetBranch + "' (discarded uncommitted edits).");
                        refreshUiState();
                        return;
                    } catch (BacktrackException inner) {
                        showError(inner.getMessage());
                    }
                }
            } else {
                showError(ex.getMessage());
            }
            refreshUiState();
        }
    }

    private void onMergeBranch() {
        if (repository == null) return;
        List<String> candidates = new ArrayList<>();
        for (String b : repository.getBranches().keySet()) {
            if (!b.equals(repository.getCurrentBranchName())) {
                candidates.add(b);
            }
        }
        if (candidates.isEmpty()) {
            showError("Create at least one other branch before merging.");
            return;
        }
        String source = (String) JOptionPane.showInputDialog(
                this,
                "Select branch to merge into '" + repository.getCurrentBranchName() + "':",
                "Three-Way Branch Merge",
                JOptionPane.PLAIN_MESSAGE,
                null,
                candidates.toArray(new String[0]),
                candidates.get(0));
        if (source == null) return;

        try {
            MergeResult result = repository.merge(source);
            refreshUiState();
            if (result.hasConflicts()) {
                StringBuilder details = new StringBuilder(result.formatSummary()).append("\n\nAffected files:\n");
                for (MergeConflict c : result.getConflicts()) {
                    details.append("• ").append(c.getFilePath()).append(" — ").append(c.getReason()).append('\n');
                }
                JOptionPane.showMessageDialog(this, details.toString(),
                        "Merge Conflicts Detected", JOptionPane.WARNING_MESSAGE);
                setStatus("Merge produced " + result.getConflicts().size()
                        + " conflict(s). Edit conflict markers in the File Editor tab and commit.");
            } else {
                JOptionPane.showMessageDialog(this, result.formatSummary(),
                        "Merge Complete", JOptionPane.INFORMATION_MESSAGE);
                setStatus(result.formatSummary());
            }
        } catch (BacktrackException ex) {
            showError(ex.getMessage());
        }
    }

    private void onDeleteBranch() {
        if (repository == null) return;
        List<String> candidates = new ArrayList<>();
        for (String b : repository.getBranches().keySet()) {
            if (!b.equals(repository.getCurrentBranchName())) {
                candidates.add(b);
            }
        }
        if (candidates.isEmpty()) {
            showError("No other branch available to delete.");
            return;
        }
        String victim = (String) JOptionPane.showInputDialog(
                this,
                "Select branch to delete:",
                "Delete Branch",
                JOptionPane.PLAIN_MESSAGE,
                null,
                candidates.toArray(new String[0]),
                candidates.get(0));
        if (victim == null) return;
        try {
            repository.deleteBranch(victim);
            setStatus("Deleted branch '" + victim + "'.");
            refreshUiState();
        } catch (BacktrackException ex) {
            showError(ex.getMessage());
        }
    }

    private void onTrackSelected() {
        if (repository == null) return;
        FileListItem selected = fileList.getSelectedValue();
        if (selected == null) return;
        try {
            repository.trackFile(selected.path);
            setStatus("Now tracking: " + selected.path);
            refreshUiState();
        } catch (BacktrackException ex) {
            showError(ex.getMessage());
        }
    }

    private void onTrackAll() {
        if (repository == null) return;
        try {
            List<String> added = repository.trackAllFiles();
            setStatus("Tracked " + added.size() + " new file(s).");
            refreshUiState();
        } catch (BacktrackException ex) {
            showError(ex.getMessage());
        }
    }

    private void onUntrackSelected() {
        if (repository == null) return;
        FileListItem selected = fileList.getSelectedValue();
        if (selected == null) return;
        try {
            repository.untrackFile(selected.path);
            setStatus("Untracked: " + selected.path);
            refreshUiState();
        } catch (BacktrackException ex) {
            showError(ex.getMessage());
        }
    }

    private void onCreateNewFile() {
        if (repository == null) return;
        String name = JOptionPane.showInputDialog(this, "Enter relative file name (e.g. Main.java):",
                "Create New File", JOptionPane.PLAIN_MESSAGE);
        if (name == null || name.isBlank()) return;
        try {
            Path target = repository.getRootDirectory().resolve(name.trim()).normalize();
            if (!target.startsWith(repository.getRootDirectory())) {
                showError("File must stay inside repository root.");
                return;
            }
            if (Files.exists(target)) {
                showError("File already exists: " + name.trim());
                return;
            }
            if (target.getParent() != null) {
                Files.createDirectories(target.getParent());
            }
            Files.writeString(target, "// Created in BACKTRACK\n", StandardCharsets.UTF_8);
            repository.trackFile(name.trim());
            setStatus("Created and tracked " + name.trim());
            refreshUiState();
        } catch (Exception ex) {
            showError("Could not create file: " + ex.getMessage());
        }
    }

    private void onFileSelected() {
        if (repository == null) return;
        FileListItem selected = fileList.getSelectedValue();
        if (selected == null) {
            workingDiffPane.setText("");
            editorFileLabel.setText("Select a file to edit");
            fileEditorArea.setText("");
            return;
        }
        try {
            Path filePath = repository.getRootDirectory().resolve(selected.path);
            if (Files.isRegularFile(filePath)) {
                editorFileLabel.setText("Editing: " + selected.path);
                fileEditorArea.setText(Files.readString(filePath, StandardCharsets.UTF_8));
                fileEditorArea.setCaretPosition(0);
            } else {
                editorFileLabel.setText("Deleted from disk: " + selected.path);
                fileEditorArea.setText("");
            }

            if (selected.tracked) {
                FileDiff diff = repository.getHeadCommit().isPresent()
                        ? repository.diffFileWithCommit(repository.getHeadCommit().get().getId(), selected.path)
                        : repository.getDiffEngine().diffFile(selected.path, null,
                                repository.buildWorkingSnapshot().getFile(selected.path).orElse(null));
                renderDiff(workingDiffPane, List.of(diff));
            } else {
                renderPlainMessage(workingDiffPane,
                        "File '" + selected.path + "' is untracked. Click 'Track' to include it in commits.");
            }
        } catch (Exception ex) {
            showError("Failed to inspect file: " + ex.getMessage());
        }
    }

    private void onSaveEditorFile() {
        if (repository == null) return;
        FileListItem selected = fileList.getSelectedValue();
        if (selected == null) return;
        try {
            Path target = repository.getRootDirectory().resolve(selected.path);
            Files.writeString(target, fileEditorArea.getText(), StandardCharsets.UTF_8);
            setStatus("Saved changes to " + selected.path);
            refreshUiState();
        } catch (IOException ex) {
            showError("Failed to save file: " + ex.getMessage());
        }
    }

    private void onCommit() {
        if (repository == null) return;
        String msg = commitMessageField.getText().trim();
        try {
            HealthReport preview = repository.previewCommitHealth(msg);
            if (preview.getRating() == HealthRating.RISKY) {
                int choice = JOptionPane.showConfirmDialog(
                        this,
                        "Commit Health Meter rated this commit RISKY (" + preview.getScore()
                                + "/100).\n\n" + preview.formatSummary()
                                + "\nDo you still want to create this commit?",
                        "Commit Health Warning",
                        JOptionPane.YES_NO_OPTION,
                        JOptionPane.WARNING_MESSAGE);
                if (choice != JOptionPane.YES_OPTION) {
                    setStatus("Commit paused so you can address health warnings.");
                    return;
                }
            }
            Commit created = repository.commit(msg);
            commitMessageField.setText("");
            setStatus("Created commit " + created);
            refreshUiState();
        } catch (BacktrackException ex) {
            showError(ex.getMessage());
        }
    }

    private void onCommitRowSelected() {
        int row = historyTable.getSelectedRow();
        if (repository == null || row < 0 || row >= displayedCommits.size()) {
            return;
        }
        Commit selected = displayedCommits.get(row);
        commitHealthDetailArea.setText(selected.getHealthReport().formatSummary()
                + "\nFiles in snapshot (" + selected.getSnapshot().size() + "):\n"
                + String.join("\n", selected.getSnapshot().getFilePaths()));
        commitHealthDetailArea.setCaretPosition(0);

        try {
            List<FileDiff> diffs;
            if (selected.getParentId().isPresent()) {
                diffs = repository.diffCommits(selected.getParentId().get(), selected.getId());
            } else {
                diffs = repository.getDiffEngine().diffSnapshots(null, selected.getSnapshot());
            }
            renderDiff(commitDetailDiffPane, diffs);
        } catch (BacktrackException ex) {
            renderPlainMessage(commitDetailDiffPane, "Could not compute commit diff: " + ex.getMessage());
        }
    }

    private void onRestoreCommit() {
        int row = historyTable.getSelectedRow();
        if (repository == null || row < 0 || row >= displayedCommits.size()) {
            showError("Select a commit in the history table first.");
            return;
        }
        Commit target = displayedCommits.get(row);
        int confirm = JOptionPane.showConfirmDialog(this,
                "Restore working directory files to commit " + target.getShortId()
                        + " ('" + target.getMessage() + "')?\nCommit history will be preserved.",
                "Restore Working Files", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) return;

        try {
            repository.restoreWorkingFiles(target.getId());
            setStatus("Restored working files to commit " + target.getShortId());
            refreshUiState();
        } catch (BacktrackException ex) {
            showError(ex.getMessage());
        }
    }

    private void onRollbackCommit() {
        int row = historyTable.getSelectedRow();
        if (repository == null || row < 0 || row >= displayedCommits.size()) {
            showError("Select a commit in the history table first.");
            return;
        }
        Commit target = displayedCommits.get(row);
        int confirm = JOptionPane.showConfirmDialog(this,
                "Move branch '" + repository.getCurrentBranchName() + "' pointer back to "
                        + target.getShortId() + " and restore working files?",
                "Rollback Branch", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) return;

        try {
            repository.rollbackBranchTo(target.getId());
            setStatus("Rolled back branch '" + repository.getCurrentBranchName()
                    + "' to commit " + target.getShortId());
            refreshUiState();
        } catch (BacktrackException ex) {
            showError(ex.getMessage());
        }
    }

    private void onCompareTwoCommits() {
        if (repository == null || displayedCommits.size() < 2) {
            showError("Need at least two commits to compare.");
            return;
        }
        String[] options = displayedCommits.stream()
                .map(c -> c.getShortId() + " - " + c.getMessage())
                .toArray(String[]::new);
        String oldPick = (String) JOptionPane.showInputDialog(this, "Choose base (older) commit:",
                "Compare Commits", JOptionPane.PLAIN_MESSAGE, null, options, options[options.length - 1]);
        if (oldPick == null) return;
        String newPick = (String) JOptionPane.showInputDialog(this, "Choose target (newer) commit:",
                "Compare Commits", JOptionPane.PLAIN_MESSAGE, null, options, options[0]);
        if (newPick == null) return;

        try {
            String oldId = oldPick.split(" ")[0];
            String newId = newPick.split(" ")[0];
            List<FileDiff> diffs = repository.diffCommits(oldId, newId);
            renderDiff(commitDetailDiffPane, diffs);
            setStatus("Comparing commit " + oldId + " -> " + newId);
        } catch (BacktrackException ex) {
            showError(ex.getMessage());
        }
    }

    private void refreshUiState() {
        updatingUi = true;
        try {
            boolean hasRepo = repository != null;
            branchComboBox.setEnabled(hasRepo);
            newBranchBtn.setEnabled(hasRepo);
            mergeBranchBtn.setEnabled(hasRepo);
            deleteBranchBtn.setEnabled(hasRepo);
            trackSelectedBtn.setEnabled(hasRepo);
            trackAllBtn.setEnabled(hasRepo);
            untrackBtn.setEnabled(hasRepo);
            newFileBtn.setEnabled(hasRepo);
            refreshBtn.setEnabled(hasRepo);
            saveEditorBtn.setEnabled(hasRepo);
            evaluateHealthBtn.setEnabled(hasRepo);
            commitBtn.setEnabled(hasRepo);
            restoreCommitBtn.setEnabled(hasRepo);
            rollbackCommitBtn.setEnabled(hasRepo);
            compareCommitsBtn.setEnabled(hasRepo);

            if (!hasRepo) {
                repoPathLabel.setText("No repository open");
                branchComboBox.removeAllItems();
                fileListModel.clear();
                historyTableModel.setRowCount(0);
                displayedCommits.clear();
                updateHealthDisplay(new HealthReport(100, List.of()));
                return;
            }

            repoPathLabel.setText(repository.getRootDirectory().toString());
            branchComboBox.removeAllItems();
            for (Branch b : repository.getBranches().values()) {
                branchComboBox.addItem(b.getName());
            }
            branchComboBox.setSelectedItem(repository.getCurrentBranchName());

            // Files
            String prevSelectedPath = fileList.getSelectedValue() != null ? fileList.getSelectedValue().path : null;
            fileListModel.clear();
            Map<String, FileDiff.Status> statusMap = repository.getWorkingStatus();
            for (Map.Entry<String, FileDiff.Status> entry : statusMap.entrySet()) {
                fileListModel.addElement(new FileListItem(entry.getKey(), true, entry.getValue().name()));
            }
            for (String untracked : repository.getUntrackedFiles()) {
                fileListModel.addElement(new FileListItem(untracked, false, "UNTRACKED"));
            }

            if (prevSelectedPath != null) {
                for (int i = 0; i < fileListModel.size(); i++) {
                    if (fileListModel.get(i).path.equals(prevSelectedPath)) {
                        fileList.setSelectedIndex(i);
                        break;
                    }
                }
            } else if (!fileListModel.isEmpty()) {
                fileList.setSelectedIndex(0);
            }

            // History
            historyTableModel.setRowCount(0);
            displayedCommits.clear();
            List<Commit> branchCommits = repository.getBranchHistory(repository.getCurrentBranchName());
            displayedCommits.addAll(branchCommits);
            for (Commit c : branchCommits) {
                HealthReport hr = c.getHealthReport();
                historyTableModel.addRow(new Object[]{
                        c.getShortId(),
                        c.getBranchName(),
                        c.getMessage(),
                        c.getFormattedTimestamp(),
                        hr.getScore() + "/100 (" + hr.getRating().getLabel() + ")"
                });
            }

            // Working tree overview diff if no file selected
            if (fileList.getSelectedValue() == null) {
                renderDiff(workingDiffPane, repository.diffWorkingTree());
            } else {
                onFileSelected();
            }

            updateLiveHealthMeter();
        } catch (BacktrackException ex) {
            showError(ex.getMessage());
        } finally {
            updatingUi = false;
        }
    }

    private void updateLiveHealthMeter() {
        if (repository == null) return;
        try {
            HealthReport report = repository.previewCommitHealth(commitMessageField.getText());
            updateHealthDisplay(report);
        } catch (BacktrackException ex) {
            setStatus("Health preview error: " + ex.getMessage());
        }
    }

    private void updateHealthDisplay(HealthReport report) {
        int score = report.getScore();
        Color color = report.getRating().getDisplayColor();
        healthProgressBar.setValue(score);
        healthProgressBar.setString(score + " / 100");
        healthProgressBar.setForeground(color);

        healthScoreBadge.setText(score + "/100 (" + report.getRating().getLabel() + ")");
        healthScoreBadge.setBackground(color);
        healthScoreBadge.setForeground(Color.WHITE);

        warningListModel.clear();
        if (report.getWarnings().isEmpty()) {
            warningListModel.addElement("No safety warnings. Ready for a clean commit!");
        } else {
            for (HealthWarning w : report.getWarnings()) {
                warningListModel.addElement(w.toString());
            }
        }
    }

    private void renderDiff(JTextPane pane, List<FileDiff> diffs) {
        StyledDocument doc = pane.getStyledDocument();
        pane.setText("");

        Style headerStyle = pane.addStyle("header", null);
        StyleConstants.setBold(headerStyle, true);
        StyleConstants.setForeground(headerStyle, ACCENT_PRIMARY);

        Style addedStyle = pane.addStyle("added", null);
        StyleConstants.setForeground(addedStyle, new Color(21, 128, 61));
        StyleConstants.setBackground(addedStyle, new Color(220, 252, 231));

        Style removedStyle = pane.addStyle("removed", null);
        StyleConstants.setForeground(removedStyle, new Color(185, 28, 28));
        StyleConstants.setBackground(removedStyle, new Color(254, 226, 226));

        Style contextStyle = pane.addStyle("context", null);
        StyleConstants.setForeground(contextStyle, new Color(55, 65, 81));

        try {
            boolean anyDiff = false;
            for (FileDiff diff : diffs) {
                anyDiff = true;
                doc.insertString(doc.getLength(),
                        "=== " + diff.getFilePath() + " [" + diff.getStatus()
                                + " | +" + diff.getAddedCount() + " -" + diff.getRemovedCount() + "] ===\n",
                        headerStyle);
                for (DiffLine line : diff.getLines()) {
                    Style style = switch (line.getType()) {
                        case ADDED -> addedStyle;
                        case REMOVED -> removedStyle;
                        case CONTEXT -> contextStyle;
                    };
                    doc.insertString(doc.getLength(), line.formatLine() + "\n", style);
                }
                doc.insertString(doc.getLength(), "\n", contextStyle);
            }
            if (!anyDiff) {
                doc.insertString(0, "No tracked files or differences to display.", contextStyle);
            }
            pane.setCaretPosition(0);
        } catch (BadLocationException ignored) {
        }
    }

    private void renderPlainMessage(JTextPane pane, String message) {
        pane.setText(message);
        pane.setCaretPosition(0);
    }

    private void setStatus(String msg) {
        statusBarLabel.setText(msg);
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "BACKTRACK Error", JOptionPane.ERROR_MESSAGE);
        setStatus("Error: " + message);
    }

    private record FileListItem(String path, boolean tracked, String badge) {
        @Override
        public String toString() {
            return "[" + badge + "] " + path;
        }
    }

    private static class FileListCellRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(
                JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            if (value instanceof FileListItem item && !isSelected) {
                switch (item.badge) {
                    case "ADDED" -> setForeground(new Color(21, 128, 61));
                    case "MODIFIED" -> setForeground(new Color(180, 83, 9));
                    case "DELETED" -> setForeground(new Color(185, 28, 28));
                    case "UNTRACKED" -> setForeground(new Color(100, 116, 139));
                    default -> setForeground(new Color(30, 41, 59));
                }
            }
            return this;
        }
    }

    private static class HealthTableCellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(
                JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            if (!isSelected && value != null) {
                String text = value.toString();
                if (text.contains("Risky")) {
                    setForeground(HealthRating.RISKY.getDisplayColor());
                } else if (text.contains("Needs Attention")) {
                    setForeground(HealthRating.NEEDS_ATTENTION.getDisplayColor());
                } else {
                    setForeground(HealthRating.SAFE.getDisplayColor());
                }
                setFont(getFont().deriveFont(Font.BOLD));
            }
            return this;
        }
    }

    public static void launch(Path initialRepoPath) {
        SwingUtilities.invokeLater(() -> {
            BacktrackSwingApp app = new BacktrackSwingApp(initialRepoPath);
            app.setVisible(true);
        });
    }
}
