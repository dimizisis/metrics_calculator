package gui;

import infrastructure.entities.Project;
import main.ProjectMetricsAnalyzer;
import output.ResultPrinter;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDropEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.prefs.Preferences;

public class GUI extends JFrame {

    private static final Color ERROR_COLOR = new Color(0xB00020);
    private static final Color SUCCESS_COLOR = new Color(0x1E7E34);

    private static final String PREF_PROJECT_DIR = "projectDir";
    private static final String PREF_OUTPUT_DIR = "outputDir";

    static {
        // Must run before any component is created, so it lives in the class initializer.
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // Fall back to the default look and feel.
        }
    }

    private final Preferences prefs = Preferences.userNodeForPackage(GUI.class);

    private final HintTextField projectField = new HintTextField("Select or drop the project's root folder");
    private final HintTextField outputField = new HintTextField("Same as the project folder");
    private final JButton projectBrowseButton = new JButton("Browse…");
    private final JButton outputBrowseButton = new JButton("Browse…");
    private final JButton analyzeButton = new JButton("Analyze");
    private final JProgressBar progressBar = new JProgressBar(0, 100);
    private final JLabel statusLabel = new JLabel(" ");
    private final JButton openCsvButton = new JButton("Open CSV");
    private final JButton openFolderButton = new JButton("Open folder");
    private final JFileChooser folderChooser = new JFileChooser();

    private boolean running;
    /** True while the status line shows the outcome of the last run; editing a field clears it. */
    private boolean showingResult;
    private File lastCsv;

    public GUI() {
        super("Metrics Calculator");
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setContentPane(buildContent());

        projectField.setText(prefs.get(PREF_PROJECT_DIR, ""));
        outputField.setText(prefs.get(PREF_OUTPUT_DIR, ""));
        wireActions();
        updateState();

        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(null);
        setVisible(true);
        analyzeButton.requestFocusInWindow();
    }

    // ---------------------------------------------------------------- layout

    private JPanel buildContent() {
        JPanel content = new JPanel(new GridBagLayout());
        content.setBorder(new EmptyBorder(16, 18, 16, 18));

        JLabel title = new JLabel("Metrics Calculator");
        title.setFont(title.getFont().deriveFont(Font.BOLD, title.getFont().getSize2D() + 7f));
        JLabel subtitle = new JLabel("Calculate quality metrics (C&K, QMOOD, …) for a Java project and export them as CSV.");
        subtitle.setForeground(hintColor());

        JLabel projectLabel = fieldLabel("Project folder", 'P', projectField);
        JLabel outputLabel = fieldLabel("Output folder", 'O', outputField);

        progressBar.setStringPainted(true);
        progressBar.setString("");
        progressBar.setVisible(false);

        openCsvButton.setMnemonic('C');
        openFolderButton.setMnemonic('F');
        openCsvButton.setVisible(false);
        openFolderButton.setVisible(false);
        JPanel resultButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        resultButtons.add(openCsvButton);
        resultButtons.add(Box.createHorizontalStrut(6));
        resultButtons.add(openFolderButton);

        analyzeButton.setMnemonic('A');
        analyzeButton.setFont(analyzeButton.getFont().deriveFont(Font.BOLD));
        analyzeButton.setPreferredSize(new Dimension(130, analyzeButton.getPreferredSize().height + 6));
        getRootPane().setDefaultButton(analyzeButton);

        int row = 0;
        place(content, title, 0, row++, 2, 0, 0);
        place(content, subtitle, 0, row++, 2, 2, 0);

        place(content, projectLabel, 0, row++, 2, 16, 0);
        place(content, projectField, 0, row, 1, 4, 1.0);
        place(content, projectBrowseButton, 1, row++, 1, 4, 0);

        place(content, outputLabel, 0, row++, 2, 12, 0);
        place(content, outputField, 0, row, 1, 4, 1.0);
        place(content, outputBrowseButton, 1, row++, 1, 4, 0);


        place(content, new JSeparator(), 0, row++, 2, 16, 1.0);
        place(content, progressBar, 0, row++, 2, 12, 1.0);
        place(content, statusLabel, 0, row++, 2, 8, 1.0);
        place(content, resultButtons, 0, row, 1, 12, 1.0);
        place(content, analyzeButton, 1, row, 1, 12, 0);

        // Dropping a folder anywhere on the window sets the project folder.
        installFolderDrop(content, projectField);
        installFolderDrop(projectField, projectField);
        installFolderDrop(outputField, outputField);
        return content;
    }

    private static JLabel fieldLabel(String text, char mnemonic, JComponent target) {
        JLabel label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(Font.BOLD));
        label.setDisplayedMnemonic(mnemonic);
        label.setLabelFor(target);
        return label;
    }

    private static void place(JPanel panel, JComponent component, int x, int y, int width, int topGap, double weightX) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = x;
        c.gridy = y;
        c.gridwidth = width;
        c.weightx = weightX;
        c.anchor = GridBagConstraints.WEST;
        // The right-hand column (Browse/Analyze buttons) is filled so the buttons share one width.
        boolean rightColumn = x == 1 && width == 1;
        c.fill = weightX > 0 || rightColumn ? GridBagConstraints.HORIZONTAL : GridBagConstraints.NONE;
        c.insets = new Insets(topGap, 0, 0, x == 0 && width == 1 ? 8 : 0);
        panel.add(component, c);
    }

    // ---------------------------------------------------------------- behaviour

    private void wireActions() {
        DocumentListener onEdit = new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { fieldsEdited(); }
            @Override public void removeUpdate(DocumentEvent e) { fieldsEdited(); }
            @Override public void changedUpdate(DocumentEvent e) { fieldsEdited(); }
        };
        projectField.getDocument().addDocumentListener(onEdit);
        outputField.getDocument().addDocumentListener(onEdit);

        projectBrowseButton.addActionListener(_ -> browse(projectField, "Choose the project's root folder"));
        outputBrowseButton.addActionListener(_ -> browse(outputField, "Choose the output folder"));
        analyzeButton.addActionListener(_ -> startAnalysis());
        openCsvButton.addActionListener(_ -> open(lastCsv));
        openFolderButton.addActionListener(_ -> open(lastCsv.getParentFile()));
    }

    private void fieldsEdited() {
        showingResult = false;
        updateState();
    }

    /** Enables the Analyze button only for valid input and shows what is wrong otherwise. */
    private void updateState() {
        Path project = toPath(projectField.getText());
        Path output = toPath(outputField.getText());
        boolean projectOk = project != null && Files.isDirectory(project);
        boolean outputOk = outputField.getText().isBlank() || (output != null && Files.isDirectory(output));
        analyzeButton.setEnabled(!running && projectOk && outputOk);

        if (running || showingResult) {
            return;
        }
        openCsvButton.setVisible(false);
        openFolderButton.setVisible(false);
        if (projectField.getText().isBlank()) {
            setStatus("Choose the project's root folder (the one that contains the src folders).", null);
        } else if (!projectOk) {
            setStatus("Project folder not found.", ERROR_COLOR);
        } else if (!outputOk) {
            setStatus("Output folder not found.", ERROR_COLOR);
        } else {
            setStatus("Ready. Press Enter or click Analyze.", null);
        }
    }

    private void browse(JTextField target, String title) {
        Path current = toPath(target.getText());
        Path fallback = toPath(projectField.getText());
        if (current != null && Files.isDirectory(current)) {
            folderChooser.setCurrentDirectory(current.toFile());
        } else if (fallback != null && Files.isDirectory(fallback)) {
            folderChooser.setCurrentDirectory(fallback.toFile());
        }
        folderChooser.setDialogTitle(title);
        folderChooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (folderChooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            target.setText(folderChooser.getSelectedFile().getAbsolutePath());
        }
    }

    /** Runs on the EDT: saves the settings, locks the form and starts the analysis on a virtual thread. */
    private void startAnalysis() {
        Path project = toPath(projectField.getText());
        if (project == null || !analyzeButton.isEnabled()) {
            return;
        }
        project = project.toAbsolutePath();
        Path outputPath = toPath(outputField.getText());
        Path output = outputPath == null ? project : outputPath.toAbsolutePath();

        prefs.put(PREF_PROJECT_DIR, project.toString());
        prefs.put(PREF_OUTPUT_DIR, outputField.getText().isBlank() ? "" : output.toString());

        setRunning(true);
        ProjectMetricsAnalyzer analyzer = new ProjectMetricsAnalyzer(new Project(project.toString()));
        long startedAt = System.nanoTime();
        Timer ticker = new Timer(100, _ -> showProgress(analyzer, startedAt));
        ticker.start();
        showProgress(analyzer, startedAt);

        Thread.ofVirtual().name("metrics-analysis").start(() -> {
            Outcome outcome = runAnalysis(analyzer, output);
            SwingUtilities.invokeLater(() -> {
                ticker.stop();
                finish(outcome, elapsedSince(startedAt));
            });
        });
    }

    /** Runs off the EDT. */
    private static Outcome runAnalysis(ProjectMetricsAnalyzer analyzer, Path outputDir) {
        try {
            if (analyzer.start() == -1) {
                return Outcome.failure("No Java classes could be identified in the project folder.");
            }
            File csv = outputDir.resolve("analysis_" + System.currentTimeMillis() / 1000 + ".csv").toFile();
            if (!ResultPrinter.printCSV(analyzer, csv.getPath())) {
                return Outcome.failure("Could not write " + csv + ".");
            }
            return new Outcome(csv, analyzer.getProject().getJavaFiles().size(), null);
        } catch (OutOfMemoryError e) {
            return Outcome.failure("Out of memory. Start the tool with a larger heap (e.g. java -Xmx8g -jar ...), or use the command line with fewer threads (-t 1).");
        } catch (Exception e) {
            return Outcome.failure("Analysis failed: " + e.getMessage());
        }
    }

    private void showProgress(ProjectMetricsAnalyzer analyzer, long startedAt) {
        int progress = analyzer.getOverallProgress().get();
        String elapsed = elapsedSince(startedAt);
        if (progress <= 1) {
            progressBar.setIndeterminate(true);
            progressBar.setString("");
            setStatus("Reading project files…  " + elapsed, null);
        } else if (progress < 100) {
            progressBar.setIndeterminate(false);
            progressBar.setValue(progress);
            progressBar.setString(progress + "%");
            setStatus("Analysing classes…  " + elapsed, null);
        } else {
            progressBar.setIndeterminate(true);
            progressBar.setString("");
            setStatus("Aggregating metrics and writing the CSV…  " + elapsed, null);
        }
    }

    private void finish(Outcome outcome, String elapsed) {
        setRunning(false);
        showingResult = true;
        progressBar.setIndeterminate(false);
        if (outcome.error() != null) {
            progressBar.setVisible(false);
            setStatus(outcome.error(), ERROR_COLOR);
            return;
        }
        lastCsv = outcome.csv();
        progressBar.setValue(100);
        progressBar.setString("100%");
        setStatus("Done in " + elapsed + ": " + outcome.files() + " files analysed, saved " + lastCsv.getName() + ".",
                SUCCESS_COLOR);
        boolean canOpen = Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN);
        openCsvButton.setVisible(canOpen);
        openFolderButton.setVisible(canOpen);
    }

    private void setRunning(boolean running) {
        this.running = running;
        for (JComponent c : List.of(projectField, outputField, projectBrowseButton, outputBrowseButton)) {
            c.setEnabled(!running);
        }
        analyzeButton.setText(running ? "Analyzing…" : "Analyze");
        progressBar.setVisible(true);
        openCsvButton.setVisible(false);
        openFolderButton.setVisible(false);
        setCursor(running ? Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR) : Cursor.getDefaultCursor());
        updateState();
    }

    private void setStatus(String text, Color color) {
        statusLabel.setText(text);
        statusLabel.setForeground(color != null ? color : UIManager.getColor("Label.foreground"));
    }

    private void open(File file) {
        try {
            Desktop.getDesktop().open(file);
        } catch (IOException | RuntimeException e) {
            setStatus("Could not open " + file + ": " + e.getMessage(), ERROR_COLOR);
        }
    }

    // ---------------------------------------------------------------- helpers

    /** Parses a typed/pasted path; strips the quotes Windows' "Copy as path" adds. Returns null if blank/invalid. */
    private static Path toPath(String text) {
        String trimmed = text.strip();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1).strip();
        }
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            return Path.of(trimmed);
        } catch (InvalidPathException e) {
            return null;
        }
    }

    private static String elapsedSince(long startedAt) {
        long seconds = (System.nanoTime() - startedAt) / 1_000_000_000L;
        return seconds < 60 ? seconds + "s" : (seconds / 60) + "m " + (seconds % 60) + "s";
    }

    private static Color hintColor() {
        Color color = UIManager.getColor("Label.disabledForeground");
        return color != null ? color : Color.GRAY;
    }

    /** Accepts folders dropped from the file manager; a dropped file selects its folder. */
    private void installFolderDrop(Component dropZone, JTextField target) {
        new DropTarget(dropZone, DnDConstants.ACTION_COPY, new DropTargetAdapter() {
            @Override
            public void drop(DropTargetDropEvent event) {
                if (running || !event.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    event.rejectDrop();
                    return;
                }
                event.acceptDrop(DnDConstants.ACTION_COPY);
                try {
                    List<?> files = (List<?>) event.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
                    if (!files.isEmpty() && files.getFirst() instanceof File file) {
                        File folder = file.isDirectory() ? file : file.getParentFile();
                        target.setText(folder.getAbsolutePath());
                    }
                    event.dropComplete(true);
                } catch (Exception e) {
                    event.dropComplete(false);
                }
            }
        }, true);
    }

    private record Outcome(File csv, int files, String error) {
        static Outcome failure(String error) {
            return new Outcome(null, 0, error);
        }
    }

    /** Text field that shows a grey hint while it is empty. */
    private static final class HintTextField extends JTextField {
        private final String hint;

        HintTextField(String hint) {
            super(40);
            this.hint = hint;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (!getText().isEmpty()) {
                return;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            if (Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints") instanceof Map<?, ?> hints) {
                g2.addRenderingHints(hints);
            }
            g2.setColor(hintColor());
            Insets insets = getInsets();
            FontMetrics metrics = g2.getFontMetrics(getFont());
            int y = insets.top + (getHeight() - insets.top - insets.bottom - metrics.getHeight()) / 2 + metrics.getAscent();
            g2.drawString(hint, insets.left + 2, y);
            g2.dispose();
        }
    }
}
