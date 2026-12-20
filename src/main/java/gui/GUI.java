package gui;

import main.ProjectMetricsAnalyzer;
import infrastructure.entities.Project;
import output.ResultPrinter;

import javax.swing.*;
import javax.swing.GroupLayout.Alignment;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.Dialog.ModalExclusionType;
import java.io.File;
import java.util.Objects;

public class GUI extends JFrame{
    private JButton selectInDirBtn;
    private JButton selectOutDirBtn;
    private JButton calculateBtn;
    private JTextField inputDirTextField;
    private JTextField outputDirTextField;
    private JPanel loadingSpinnerPanel;
    private JLabel percentageLabel;

    /**
     * Create the frame.
     */
    public GUI(){
        init();
    }

    void init(){
        JFileChooser dirChooser;
        setModalExclusionType(ModalExclusionType.TOOLKIT_EXCLUDE);
        JPanel contentPane = new JPanel();
        contentPane.setBorder(new EmptyBorder(5, 5, 5, 5));
        GroupLayout glContentPane = new GroupLayout(contentPane);
        glContentPane.setHorizontalGroup(
                glContentPane.createParallelGroup(Alignment.LEADING)
                        .addGap(0, 424, Short.MAX_VALUE)
        );
        glContentPane.setVerticalGroup(
                glContentPane.createParallelGroup(Alignment.LEADING)
                        .addGap(0, 251, Short.MAX_VALUE)
        );
        contentPane.setLayout(glContentPane);

        var panel = new JPanel();
        var panelUp = new JPanel();
        var panelDown = new JPanel();
        loadingSpinnerPanel = new JPanel();
        panelUp.setLayout(new GridLayout(2,2,10,10));
        selectInDirBtn = new JButton("...");
        selectInDirBtn.setHorizontalAlignment(SwingConstants.CENTER);
        selectInDirBtn.setVerticalAlignment(SwingConstants.CENTER);
        selectOutDirBtn = new JButton("...");
        selectOutDirBtn.setHorizontalAlignment(SwingConstants.CENTER);
        selectOutDirBtn.setVerticalAlignment(SwingConstants.CENTER);
        dirChooser = new JFileChooser();
        panel.setLayout(new FlowLayout(FlowLayout.CENTER, 150, 5));
        Font ioFont = new Font("Courier", Font.PLAIN,10);
        inputDirTextField = new JTextField("Project's Root Directory Path...");
        inputDirTextField.setFont(ioFont);
        outputDirTextField = new JTextField("Output Directory Path...");
        outputDirTextField.setFont(ioFont);
        panelUp.add(inputDirTextField);
        panelUp.add(selectInDirBtn);
        panelUp.add(outputDirTextField);
        panelUp.add(selectOutDirBtn);
        panelUp.setMaximumSize(panelUp.getSize());
        panelDown.setLayout(new CardLayout(0, 0));
        loadingSpinnerPanel.setLayout(new FlowLayout(FlowLayout.CENTER, 5, 5));
        loadingSpinnerPanel.setVisible(false);
        calculateBtn = new JButton("Calculate");
        panelDown.add(calculateBtn, "name_50649954272336");
        ImageIcon loading = new ImageIcon(Objects.requireNonNull(getClass().getResource("/ajax-loader.gif")));
        JLabel waitingSpinner = new JLabel("", loading, SwingConstants.CENTER);
        panel.add(panelUp);
        percentageLabel = new JLabel("%");
        Objects.requireNonNull(loadingSpinnerPanel).add(percentageLabel);
        loadingSpinnerPanel.add(waitingSpinner);
        panel.add(panelDown);
        panel.add(loadingSpinnerPanel);
        this.setContentPane(panel);
        this.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setSize(new Dimension(370, 145));
        this.setVisible(true);
        setTitle("Metrics Calculator");
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        setResizable(false);
        setBackground(new Color(227));

        Objects.requireNonNull(calculateBtn).addActionListener(e -> startCalculation());

        Objects.requireNonNull(selectInDirBtn).addActionListener(arg0 -> {
            dirChooser.setCurrentDirectory(new File(System.getProperty("user.dir")));
            dirChooser.setDialogTitle("Choose Input Directory");
            dirChooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            if (dirChooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION)
                inputDirTextField.setText(dirChooser.getSelectedFile().getAbsolutePath());
        });

        Objects.requireNonNull(selectOutDirBtn).addActionListener(arg0 -> {
            dirChooser.setCurrentDirectory(new File(System.getProperty("user.dir")));
            dirChooser.setDialogTitle("Choose Output Directory");
            dirChooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            int returnVal = dirChooser.showOpenDialog(null);
            if(returnVal == JFileChooser.APPROVE_OPTION)
                outputDirTextField.setText(dirChooser.getSelectedFile().getAbsolutePath());
        });
    }

    /**
     * Runs on the EDT: validates input, locks the UI and hands the heavy work to a virtual thread.
     */
    private void startCalculation() {
        String inputDir = inputDirTextField.getText();
        String outputDir = outputDirTextField.getText();
        if (inputDir.isEmpty() || !new File(inputDir).isDirectory()) {
            JOptionPane.showMessageDialog(null, "No input directory is set.", "I/O Error", JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (outputDir.isEmpty() || !new File(outputDir).isDirectory()) {
            JOptionPane.showMessageDialog(null, "No output directory is set.", "I/O Error", JOptionPane.ERROR_MESSAGE);
            return;
        }
        calculateBtn.setEnabled(false);
        selectInDirBtn.setEnabled(false);
        selectOutDirBtn.setEnabled(false);
        inputDirTextField.setEnabled(false);
        outputDirTextField.setEnabled(false);
        loadingSpinnerPanel.setVisible(true);
        setSize(new Dimension(370, 185));
        Thread.ofVirtual().name("calculation").start(new CalculationTask(inputDir, outputDir));
    }

    /** Shows a dialog and resets the window; may be called from any thread. */
    private void finishOnEdt(String message, String title, int messageType) {
        SwingUtilities.invokeLater(() -> {
            JOptionPane.showMessageDialog(null, message, title, messageType);
            init();
        });
    }

    private class PercentageUpdateTask implements Runnable {
        private final ProjectMetricsAnalyzer mc;
        public PercentageUpdateTask(ProjectMetricsAnalyzer mc) {
            this.mc = mc;
        }
        @Override
        public void run() {
            try {
                int progress;
                while ((progress = mc.getOverallProgress().get()) < 100) {
                    String text = progress + "%";
                    SwingUtilities.invokeLater(() -> percentageLabel.setText(text));
                    // Yield the carrier thread instead of busy-spinning on it.
                    Thread.sleep(50);
                }
                SwingUtilities.invokeLater(() -> percentageLabel.setText("100%"));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** Runs off the EDT; touches Swing only via {@link SwingUtilities#invokeLater}. */
    private class CalculationTask implements Runnable {
        private final String inputDir;
        private final String outputDir;

        CalculationTask(String inputDir, String outputDir) {
            this.inputDir = inputDir;
            this.outputDir = outputDir;
        }

        @Override
        public void run() {
            try {
                ProjectMetricsAnalyzer mc = new ProjectMetricsAnalyzer(new Project(inputDir));
                Thread progressUpdater = Thread.ofVirtual().name("percentage-update").start(new PercentageUpdateTask(mc));
                int result;
                try {
                    result = mc.start();
                } finally {
                    // Stop the updater even if progress never reached 100% (e.g. failure or no classes).
                    progressUpdater.interrupt();
                }
                if (result == -1) {
                    finishOnEdt("No classes could be identified!", "Parsing Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                ResultPrinter.printCSV(mc, outputDir + "/analysis_" + System.currentTimeMillis() / 1000 + ".csv");
                finishOnEdt("Calculation complete! File with calculations saved in " + outputDir, "Success!", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception e) {
                finishOnEdt("Calculation failed: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }
}
