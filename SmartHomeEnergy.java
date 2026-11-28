
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.*;
import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

/**
 * Smart Home Energy Management System - 3D Telemetry Dashboard
 * Standard Java Swing & Java2D implementation.
 * 
 * Execution Commands:
 * Compilation: javac SmartHomeEnergy.java
 * Execution:   java SmartHomeEnergy
 */
public class SmartHomeEnergy extends JFrame {

    private static final int APPLIANCE_COUNT = 4;
    private static final int UPDATE_INTERVAL_MS = 2000;
    private static final int MAX_GRAPH_HISTORY = 30;

    private final String[] appliances = {
        "Air Conditioner", "Fan", "Lights", "Refrigerator"
    };

    private final double[] powerIncrement = {50.0, 5.0, 3.0, 8.0};
    private final double[] thresholds = {1500.0, 90.0, 65.0, 220.0};
    private final boolean[] applianceOn = {true, true, true, true};
    private final double[] totalEnergy = new double[APPLIANCE_COUNT];
    private final double[] currentPower = new double[APPLIANCE_COUNT];
    
    // Tracks whether an appliance was tripped by threshold
    private final boolean[] trippedState = new boolean[APPLIANCE_COUNT];

    // Historical buffer for 3D live graph
    private final LinkedList<double[]> powerHistory = new LinkedList<>();

    // Interface elements
    private DefaultTableModel tableModel;
    private JTextArea eventLog;
    private JLabel totalPowerLabel;
    private JLabel totalEnergyLabel;
    private JLabel activeCountLabel;
    private JLabel systemStatusBanner;

    private final JLabel[] cardPowerLabels = new JLabel[APPLIANCE_COUNT];
    private final ApplianceIconPanel[] iconPanels = new ApplianceIconPanel[APPLIANCE_COUNT];
    private final Gauge3D[] gauges = new Gauge3D[APPLIANCE_COUNT];
    private final ToggleSwitch3D[] toggles = new ToggleSwitch3D[APPLIANCE_COUNT];
    private PowerGraph3D powerGraph;

    private Timer simulationTimer;
    private Timer animationTimer;
    private double globalAnimAngle = 0;

    public SmartHomeEnergy() {
        setTitle("Smart Home Energy Management System - 3D Telemetry Dashboard");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1150, 840));
        setSize(1300, 920);
        setLocationRelativeTo(null);

        // Seed initial history
        for (int i = 0; i < MAX_GRAPH_HISTORY; i++) {
            powerHistory.add(new double[APPLIANCE_COUNT]);
        }

        buildInterface();
        refreshAll();

        addEvent("System initialized successfully.");
        addEvent("3D Graphical Telemetry Pipeline active.");
        addEvent("Progressive load updates scheduled every 2.0s.");

        // Main simulation timer (2000 ms)
        simulationTimer = new Timer(UPDATE_INTERVAL_MS, e -> updateReadings());
        simulationTimer.start();

        // High-frequency UI animation timer (~30 FPS)
        animationTimer = new Timer(33, e -> {
            globalAnimAngle += 0.08;
            for (int i = 0; i < APPLIANCE_COUNT; i++) {
                if (gauges[i] != null) gauges[i].animateTick();
                if (iconPanels[i] != null) {
                    iconPanels[i].setRunning(applianceOn[i]);
                    iconPanels[i].repaint();
                }
            }
            if (powerGraph != null) powerGraph.repaint();
        });
        animationTimer.start();
    }

    private void buildInterface() {
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(new EmptyBorder(12, 12, 12, 12));
        root.setBackground(new Color(18, 22, 30));
        setContentPane(root);

        // Header
        Panel3D headerPanel = new Panel3D(new BorderLayout(10, 5), new Color(28, 36, 52), new Color(15, 20, 30));
        headerPanel.setBorder(new EmptyBorder(14, 20, 14, 20));

        JLabel heading = new JLabel("SMART HOME ENERGY 3D DASHBOARD");
        heading.setFont(new Font("Segoe UI", Font.BOLD, 22));
        heading.setForeground(new Color(230, 240, 255));

        JLabel subtext = new JLabel("REAL-TIME TELEMETRY  |  AUTOMATED LOAD SHEDDING  |  VOLUMETRIC METRICS");
        subtext.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        subtext.setForeground(new Color(130, 160, 195));

        headerPanel.add(heading, BorderLayout.WEST);
        headerPanel.add(subtext, BorderLayout.EAST);
        root.add(headerPanel, BorderLayout.NORTH);

        // Main Body
        JPanel body = new JPanel(new BorderLayout(10, 10));
        body.setOpaque(false);
        root.add(body, BorderLayout.CENTER);

        // Summary KPI Bar
        JPanel summaryPanel = new JPanel(new GridLayout(1, 3, 12, 0));
        summaryPanel.setOpaque(false);
        summaryPanel.setPreferredSize(new Dimension(100, 80));

        totalPowerLabel = createSummaryValueLabel("0.0 W", new Color(46, 204, 113));
        totalEnergyLabel = createSummaryValueLabel("0.0000 kWh", new Color(52, 152, 219));
        activeCountLabel = createSummaryValueLabel("4 / 4", new Color(241, 196, 15));

        summaryPanel.add(createSummaryCard("TOTAL POWER DRAW", totalPowerLabel));
        summaryPanel.add(createSummaryCard("TOTAL ACCUMULATED ENERGY", totalEnergyLabel));
        summaryPanel.add(createSummaryCard("ACTIVE LOADS", activeCountLabel));

        // Alert Banner
        systemStatusBanner = new JLabel("SYSTEM OPERATING WITHIN SAFE PARAMETERS", SwingConstants.CENTER);
        systemStatusBanner.setFont(new Font("Segoe UI", Font.BOLD, 12));
        systemStatusBanner.setOpaque(true);
        systemStatusBanner.setBackground(new Color(30, 80, 50));
        systemStatusBanner.setForeground(new Color(200, 255, 220));
        systemStatusBanner.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(40, 120, 70), 1),
            new EmptyBorder(6, 10, 6, 10)
        ));

        JPanel topContainer = new JPanel(new BorderLayout(0, 8));
        topContainer.setOpaque(false);
        topContainer.add(summaryPanel, BorderLayout.NORTH);
        topContainer.add(systemStatusBanner, BorderLayout.SOUTH);

        // Cards Center Panel
        JPanel cardsPanel = new JPanel(new GridLayout(1, 4, 10, 0));
        cardsPanel.setOpaque(false);

        for (int i = 0; i < APPLIANCE_COUNT; i++) {
            cardsPanel.add(createApplianceCard(i));
        }

        JPanel upperCenter = new JPanel(new BorderLayout(0, 8));
        upperCenter.setOpaque(false);
        upperCenter.add(topContainer, BorderLayout.NORTH);
        upperCenter.add(cardsPanel, BorderLayout.CENTER);

        body.add(upperCenter, BorderLayout.NORTH);

        // Graph and Bottom Controls
        powerGraph = new PowerGraph3D();
        powerGraph.setPreferredSize(new Dimension(100, 200));

        JPanel bottomSplit = new JPanel(new GridLayout(1, 2, 10, 0));
        bottomSplit.setOpaque(false);
        bottomSplit.setPreferredSize(new Dimension(100, 210));
        bottomSplit.add(createTablePanel());
        bottomSplit.add(createEventLogPanel());

        JPanel lowerCenter = new JPanel(new BorderLayout(0, 8));
        lowerCenter.setOpaque(false);
        lowerCenter.add(powerGraph, BorderLayout.CENTER);
        lowerCenter.add(bottomSplit, BorderLayout.SOUTH);

        body.add(lowerCenter, BorderLayout.CENTER);
    }

    private JPanel createApplianceCard(int index) {
        Panel3D card = new Panel3D(new BorderLayout(6, 6), new Color(32, 40, 56), new Color(22, 28, 40));
        card.setBorder(new EmptyBorder(10, 10, 10, 10));

        // Card Header with Custom Animated Graphic Icon
        JPanel cardHeader = new JPanel(new BorderLayout(8, 0));
        cardHeader.setOpaque(false);

        iconPanels[index] = new ApplianceIconPanel(index);
        
        JPanel titleBlock = new JPanel(new BorderLayout());
        titleBlock.setOpaque(false);
        JLabel nameLabel = new JLabel(appliances[index]);
        nameLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        nameLabel.setForeground(new Color(220, 230, 245));
        titleBlock.add(nameLabel, BorderLayout.CENTER);

        cardPowerLabels[index] = new JLabel("0.0 W / " + String.format("%.0f W", thresholds[index]));
        cardPowerLabels[index].setFont(new Font("Segoe UI", Font.PLAIN, 11));
        cardPowerLabels[index].setForeground(new Color(160, 175, 200));
        titleBlock.add(cardPowerLabels[index], BorderLayout.SOUTH);

        cardHeader.add(iconPanels[index], BorderLayout.WEST);
        cardHeader.add(titleBlock, BorderLayout.CENTER);

        // Gauge Center
        gauges[index] = new Gauge3D(thresholds[index]);

        // Footer Toggle Control
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 2));
        footer.setOpaque(false);

        JLabel toggleText = new JLabel("STATE:");
        toggleText.setFont(new Font("Segoe UI", Font.BOLD, 11));
        toggleText.setForeground(new Color(170, 185, 205));

        toggles[index] = new ToggleSwitch3D(true);
        final int appIdx = index;
        toggles[index].addToggleListener(newState -> toggleAppliance(appIdx, newState));

        footer.add(toggleText);
        footer.add(toggles[index]);

        card.add(cardHeader, BorderLayout.NORTH);
        card.add(gauges[index], BorderLayout.CENTER);
        card.add(footer, BorderLayout.SOUTH);

        return card;
    }

    private JPanel createSummaryCard(String title, JLabel valueLabel) {
        Panel3D card = new Panel3D(new BorderLayout(4, 4), new Color(28, 36, 52), new Color(20, 25, 36));
        card.setBorder(new EmptyBorder(8, 12, 8, 12));

        JLabel titleLabel = new JLabel(title, SwingConstants.CENTER);
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 10));
        titleLabel.setForeground(new Color(140, 160, 185));

        card.add(titleLabel, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        return card;
    }

    private JLabel createSummaryValueLabel(String initialText, Color color) {
        JLabel label = new JLabel(initialText, SwingConstants.CENTER);
        label.setFont(new Font("Segoe UI", Font.BOLD, 18));
        label.setForeground(color);
        return label;
    }

    private JPanel createTablePanel() {
        String[] columns = {"Appliance", "Status", "Power (W)", "Limit (W)", "Energy (kWh)"};

        tableModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        for (int i = 0; i < APPLIANCE_COUNT; i++) {
            tableModel.addRow(new Object[]{
                appliances[i], "ACTIVE", "0.0 W", String.format("%.0f W", thresholds[i]), "0.0000 kWh"
            });
        }

        JTable table = new JTable(tableModel);
        table.setRowHeight(22);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        table.setBackground(new Color(24, 30, 42));
        table.setForeground(new Color(210, 225, 240));
        table.setGridColor(new Color(40, 50, 70));
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 11));
        table.getTableHeader().setBackground(new Color(35, 45, 65));
        table.getTableHeader().setForeground(new Color(200, 220, 240));

        DefaultTableCellRenderer centerRenderer = new DefaultTableCellRenderer();
        centerRenderer.setHorizontalAlignment(JLabel.CENTER);
        for (int i = 1; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(centerRenderer);
        }

        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.getViewport().setBackground(new Color(24, 30, 42));
        scrollPane.setBorder(BorderFactory.createLineBorder(new Color(45, 55, 75)));

        Panel3D panel = new Panel3D(new BorderLayout(), new Color(26, 32, 45), new Color(18, 22, 32));
        panel.setBorder(BorderFactory.createTitledBorder(
            BorderFactory.createLineBorder(new Color(50, 65, 90)),
            "Appliance Telemetry Overview", 0, 0,
            new Font("Segoe UI", Font.BOLD, 12), new Color(170, 190, 215)
        ));
        panel.add(scrollPane, BorderLayout.CENTER);
        return panel;
    }

    private JPanel createEventLogPanel() {
        eventLog = new JTextArea();
        eventLog.setEditable(false);
        eventLog.setFont(new Font("Consolas", Font.PLAIN, 11));
        eventLog.setBackground(new Color(16, 20, 28));
        eventLog.setForeground(new Color(120, 220, 160));
        eventLog.setCaretColor(Color.WHITE);
        eventLog.setMargin(new Insets(6, 6, 6, 6));

        JScrollPane scrollPane = new JScrollPane(eventLog);
        scrollPane.setBorder(BorderFactory.createLineBorder(new Color(45, 55, 75)));

        Panel3D panel = new Panel3D(new BorderLayout(), new Color(26, 32, 45), new Color(18, 22, 32));
        panel.setBorder(BorderFactory.createTitledBorder(
            BorderFactory.createLineBorder(new Color(50, 65, 90)),
            "Real-Time Event & Alert Log", 0, 0,
            new Font("Segoe UI", Font.BOLD, 12), new Color(170, 190, 215)
        ));
        panel.add(scrollPane, BorderLayout.CENTER);
        return panel;
    }

    private void toggleAppliance(int index, boolean newState) {
        applianceOn[index] = newState;

        if (newState) {
            trippedState[index] = false;
            addEvent("MANUAL OVERRIDE: " + appliances[index] + " switched ON. Resuming from " + String.format("%.1f W", currentPower[index]) + ".");
        } else {
            trippedState[index] = false;
            addEvent("MANUAL OVERRIDE: " + appliances[index] + " switched OFF.");
        }

        refreshAll();
    }

    private void updateReadings() {
        double intervalHours = UPDATE_INTERVAL_MS / 3600000.0;
        boolean trippedThisCycle = false;
        String trippedAppliance = "";

        double[] currentSnapshot = new double[APPLIANCE_COUNT];

        for (int i = 0; i < APPLIANCE_COUNT; i++) {
            if (applianceOn[i]) {
                currentPower[i] += powerIncrement[i];
                totalEnergy[i] += (currentPower[i] * intervalHours) / 1000.0;

                if (currentPower[i] >= thresholds[i] && !trippedState[i]) {
                    applianceOn[i] = false;
                    trippedState[i] = true;
                    toggles[i].setSelected(false);
                    trippedThisCycle = true;
                    trippedAppliance = appliances[i];

                    addEvent("AUTOMATIC LOAD SHEDDING ALERT: " + appliances[i] 
                            + " breached threshold (" + String.format("%.0f W", thresholds[i]) + "). Tripped OFF.");

                    JOptionPane.showMessageDialog(
                        this,
                        "CRITICAL OVERLOAD DETECTED!\n\nAppliance: " + appliances[i]
                        + "\nShutdown Power: " + String.format("%.1f W", currentPower[i])
                        + "\nSafety Threshold: " + String.format("%.0f W", thresholds[i])
                        + "\n\nAction: Load shed automatically to prevent network instability.",
                        "Safety System Alert",
                        JOptionPane.WARNING_MESSAGE
                    );
                }
            }
            currentSnapshot[i] = applianceOn[i] ? currentPower[i] : 0.0;
        }

        if (powerHistory.size() >= MAX_GRAPH_HISTORY) {
            powerHistory.removeFirst();
        }
        powerHistory.addLast(currentSnapshot);

        if (trippedThisCycle) {
            systemStatusBanner.setText("ALERT: LOAD SHEDDING TRIGGERED - " + trippedAppliance.toUpperCase() + " SHUTDOWN");
            systemStatusBanner.setBackground(new Color(150, 40, 40));
            systemStatusBanner.setForeground(new Color(255, 220, 220));
        } else {
            boolean anyOn = false;
            for (boolean state : applianceOn) if (state) anyOn = true;
            if (anyOn) {
                systemStatusBanner.setText("SYSTEM OPERATING WITHIN SAFE PARAMETERS");
                systemStatusBanner.setBackground(new Color(30, 80, 50));
                systemStatusBanner.setForeground(new Color(200, 255, 220));
            } else {
                systemStatusBanner.setText("SYSTEM IDLE - ALL APPLIANCES INACTIVE");
                systemStatusBanner.setBackground(new Color(70, 70, 80));
                systemStatusBanner.setForeground(new Color(220, 220, 230));
            }
        }

        refreshAll();
    }

    private void refreshAll() {
        refreshTable();
        refreshCards();
        updateSummary();
    }

    private void refreshTable() {
        for (int i = 0; i < APPLIANCE_COUNT; i++) {
            tableModel.setValueAt(applianceOn[i] ? "ACTIVE" : "SHUTDOWN", i, 1);
            tableModel.setValueAt(String.format("%.1f W", currentPower[i]), i, 2);
            tableModel.setValueAt(String.format("%.0f W", thresholds[i]), i, 3);
            tableModel.setValueAt(String.format("%.4f kWh", totalEnergy[i]), i, 4);
        }
    }

    private void refreshCards() {
        for (int i = 0; i < APPLIANCE_COUNT; i++) {
            cardPowerLabels[i].setText(String.format("%.1f W / %.0f W", currentPower[i], thresholds[i]));
            gauges[i].setTargetValue(currentPower[i]);
            iconPanels[i].setRunning(applianceOn[i]);
            
            if (trippedState[i] && !applianceOn[i]) {
                toggles[i].setSelected(false);
            }
        }
    }

    private void updateSummary() {
        double totalActivePower = 0;
        double energySum = 0;
        int activeCount = 0;

        for (int i = 0; i < APPLIANCE_COUNT; i++) {
            if (applianceOn[i]) {
                totalActivePower += currentPower[i];
                activeCount++;
            }
            energySum += totalEnergy[i];
        }

        totalPowerLabel.setText(String.format("%.1f W", totalActivePower));
        totalEnergyLabel.setText(String.format("%.4f kWh", energySum));
        activeCountLabel.setText(activeCount + " / " + APPLIANCE_COUNT);
    }

    private void addEvent(String message) {
        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        String entry = "[" + time + "] " + message;

        if (eventLog != null) {
            eventLog.append(entry + "\n");
            eventLog.setCaretPosition(eventLog.getDocument().getLength());
        }

        try (FileWriter writer = new FileWriter("energy_events.csv", true)) {
            writer.write("\"" + time + "\",\"" + message.replace("\"", "\"\"") + "\"\n");
        } catch (IOException ex) {
            System.err.println("Logging error: " + ex.getMessage());
        }
    }

    private static class Panel3D extends JPanel {
        private final Color topColor;
        private final Color bottomColor;

        Panel3D(LayoutManager layout, Color topColor, Color bottomColor) {
            super(layout);
            this.topColor = topColor;
            this.bottomColor = bottomColor;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();

            g2.setColor(new Color(0, 0, 0, 80));
            g2.fillRoundRect(2, 2, w - 4, h - 4, 12, 12);

            GradientPaint gp = new GradientPaint(0, 0, topColor, 0, h, bottomColor);
            g2.setPaint(gp);
            g2.fillRoundRect(0, 0, w - 2, h - 2, 12, 12);

            g2.setColor(new Color(255, 255, 255, 35));
            g2.drawRoundRect(0, 0, w - 3, h - 3, 12, 12);

            g2.setColor(new Color(0, 0, 0, 90));
            g2.drawRoundRect(1, 1, w - 3, h - 3, 10, 10);

            g2.dispose();
            super.paintComponent(g);
        }
    }

    private class ApplianceIconPanel extends JPanel {
        private final int index;
        private boolean isRunning = true;

        ApplianceIconPanel(int index) {
            this.index = index;
            setOpaque(false);
            setPreferredSize(new Dimension(34, 34));
        }

        void setRunning(boolean running) {
            this.isRunning = running;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int cx = getWidth() / 2;
            int cy = getHeight() / 2;

            if (isRunning) {
                g2.setColor(new Color(46, 204, 113, 40));
                g2.fillOval(0, 0, getWidth(), getHeight());
                g2.setColor(new Color(46, 204, 113, 120));
                g2.drawOval(0, 0, getWidth() - 1, getHeight() - 1);
            } else {
                g2.setColor(new Color(60, 70, 85, 80));
                g2.fillOval(0, 0, getWidth(), getHeight());
                g2.setColor(new Color(90, 100, 115, 100));
                g2.drawOval(0, 0, getWidth() - 1, getHeight() - 1);
            }

            g2.setColor(isRunning ? new Color(46, 204, 113) : new Color(130, 140, 155));

            if (index == 0) {
                g2.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                AffineTransform old = g2.getTransform();
                if (isRunning) {
                    g2.rotate(globalAnimAngle, cx, cy);
                }
                for (int i = 0; i < 4; i++) {
                    g2.drawLine(cx, cy - 11, cx, cy + 11);
                    g2.drawLine(cx - 8, cy - 6, cx + 8, cy + 6);
                    g2.rotate(Math.PI / 2, cx, cy);
                }
                g2.setTransform(old);

            } else if (index == 1) {
                g2.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                AffineTransform old = g2.getTransform();
                if (isRunning) {
                    g2.rotate(globalAnimAngle * 3.5, cx, cy);
                }
                for (int i = 0; i < 3; i++) {
                    g2.fillArc(cx - 10, cy - 10, 20, 20, i * 120, 45);
                }
                g2.setTransform(old);
                g2.setColor(isRunning ? Color.WHITE : new Color(160, 170, 185));
                g2.fillOval(cx - 3, cy - 3, 6, 6);

            } else if (index == 2) {
                if (isRunning) {
                    g2.setColor(new Color(241, 196, 15, 80));
                    g2.fillOval(cx - 12, cy - 12, 24, 24);
                    g2.setColor(new Color(241, 196, 15));
                }
                g2.setStroke(new BasicStroke(2));
                g2.drawOval(cx - 7, cy - 11, 14, 14);
                g2.fillRect(cx - 3, cy + 3, 6, 5);
                g2.drawLine(cx - 2, cy + 9, cx + 2, cy + 9);

            } else if (index == 3) {
                g2.setStroke(new BasicStroke(2));
                g2.drawRect(cx - 7, cy - 11, 14, 22);
                g2.drawLine(cx - 7, cy - 2, cx + 7, cy - 2);
                if (isRunning) {
                    g2.setColor(new Color(52, 152, 219));
                    g2.fillRect(cx - 4, cy - 8, 4, 4);
                } else {
                    g2.setColor(new Color(100, 110, 125));
                    g2.fillRect(cx - 4, cy - 8, 4, 4);
                }
            }

            g2.dispose();
        }
    }

    private static class Gauge3D extends JPanel {
        private final double maxThreshold;
        private double targetValue = 0;
        private double animatedValue = 0;

        Gauge3D(double maxThreshold) {
            this.maxThreshold = Math.max(1.0, maxThreshold);
            setOpaque(false);
            setPreferredSize(new Dimension(180, 140));
        }

        void setTargetValue(double val) {
            this.targetValue = Math.max(0, val);
        }

        void animateTick() {
            if (Math.abs(animatedValue - targetValue) > 0.1) {
                animatedValue += (targetValue - animatedValue) * 0.15;
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();

            int paddingTop = 16;
            int paddingBottom = 20;
            int paddingX = 12;

            int availW = w - (2 * paddingX);
            int availH = h - paddingTop - paddingBottom;

            int radius = Math.min(availW / 2, availH);
            if (radius < 10) radius = 10;
            int size = radius * 2;

            int cx = w / 2;
            int cy = paddingTop + radius;

            g2.setStroke(new BasicStroke(12, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.setColor(new Color(30, 40, 55));
            g2.drawArc(cx - radius, cy - radius, size, size, 0, 180);

            double ratio = animatedValue / maxThreshold;
            double displayRatio = Math.min(1.0, ratio);
            int sweepAngle = (int) (-180 * displayRatio);

            Color arcColor = ratio > 1.0 ? new Color(180, 40, 40) :
                             ratio > 0.85 ? new Color(231, 76, 60) :
                             ratio > 0.60 ? new Color(241, 196, 15) : new Color(46, 204, 113);

            g2.setColor(arcColor);
            if (displayRatio > 0) {
                g2.drawArc(cx - radius, cy - radius, size, size, 180, sweepAngle);
            }

            GradientPaint glassGradient = new GradientPaint(
                cx, cy - radius, new Color(255, 255, 255, 40),
                cx, cy, new Color(255, 255, 255, 0)
            );
            g2.setPaint(glassGradient);
            g2.fillArc(cx - radius + 6, cy - radius + 6, size - 12, size - 12, 0, 180);

            double needleAngle = Math.toRadians(180 - (displayRatio * 180));
            int nx = cx + (int) ((radius - 15) * Math.cos(needleAngle));
            int ny = cy - (int) ((radius - 15) * Math.sin(needleAngle));

            g2.setColor(new Color(0, 0, 0, 100));
            g2.setStroke(new BasicStroke(4));
            g2.drawLine(cx + 2, cy + 2, nx + 2, ny + 2);

            g2.setColor(new Color(236, 240, 241));
            g2.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.drawLine(cx, cy, nx, ny);

            RadialGradientPaint capGradient = new RadialGradientPaint(
                cx - 2, cy - 2, 10,
                new float[]{0.0f, 1.0f},
                new Color[]{new Color(180, 200, 220), new Color(40, 50, 70)}
            );
            g2.setPaint(capGradient);
            g2.fillOval(cx - 8, cy - 8, 16, 16);

            g2.setColor(Color.WHITE);
            g2.setFont(new Font("Segoe UI", Font.BOLD, 14));
            String valStr = String.format("%.0f W", animatedValue);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(valStr, cx - fm.stringWidth(valStr) / 2, cy - 18);

            g2.setFont(new Font("Segoe UI", Font.PLAIN, 10));
            g2.setColor(ratio > 1.0 ? new Color(255, 100, 100) : new Color(140, 160, 185));
            String pctStr = String.format("%.0f%% limit", ratio * 100);
            FontMetrics fm2 = g2.getFontMetrics();
            g2.drawString(pctStr, cx - fm2.stringWidth(pctStr) / 2, cy - 3);

            g2.dispose();
        }
    }

    private static class ToggleSwitch3D extends JComponent {
        private boolean selected;
        private double knobPosition;
        private final List<ToggleListener> listeners = new ArrayList<>();

        interface ToggleListener {
            void onToggle(boolean newState);
        }

        ToggleSwitch3D(boolean initialState) {
            this.selected = initialState;
            this.knobPosition = initialState ? 1.0 : 0.0;
            setPreferredSize(new Dimension(54, 26));
            setCursor(new Cursor(Cursor.HAND_CURSOR));

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    setSelected(!selected);
                    for (ToggleListener l : listeners) {
                        l.onToggle(selected);
                    }
                }
            });

            Timer anim = new Timer(15, e -> {
                double target = selected ? 1.0 : 0.0;
                if (Math.abs(knobPosition - target) > 0.05) {
                    knobPosition += (target - knobPosition) * 0.25;
                    repaint();
                } else {
                    knobPosition = target;
                    repaint();
                }
            });
            anim.start();
        }

        void setSelected(boolean state) {
            this.selected = state;
            repaint();
        }

        void addToggleListener(ToggleListener l) {
            listeners.add(l);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();

            Color trackColor = selected ? new Color(39, 174, 96) : new Color(120, 40, 40);
            g2.setColor(trackColor);
            g2.fillRoundRect(0, 2, w, h - 4, h - 4, h - 4);

            g2.setColor(new Color(0, 0, 0, 80));
            g2.drawRoundRect(0, 2, w - 1, h - 5, h - 4, h - 4);

            int knobDiameter = h - 6;
            int minX = 3;
            int maxX = w - knobDiameter - 3;
            int currentX = (int) (minX + (maxX - minX) * knobPosition);

            RadialGradientPaint knobGradient = new RadialGradientPaint(
                currentX + knobDiameter / 3, 3 + knobDiameter / 3, knobDiameter,
                new float[]{0.0f, 0.8f, 1.0f},
                new Color[]{new Color(255, 255, 255), new Color(210, 215, 225), new Color(140, 150, 165)}
            );

            g2.setColor(new Color(0, 0, 0, 100));
            g2.fillOval(currentX + 1, 4, knobDiameter, knobDiameter);

            g2.setPaint(knobGradient);
            g2.fillOval(currentX, 3, knobDiameter, knobDiameter);

            g2.dispose();
        }
    }

    private class PowerGraph3D extends Panel3D {
        private final Color[] lineColors = {
            new Color(52, 152, 219),  // AC: Blue
            new Color(155, 89, 182),  // Fan: Purple
            new Color(241, 196, 15),  // Lights: Yellow
            new Color(230, 126, 34)   // Refrigerator: Orange
        };
        private final GraphCanvas canvas;

        PowerGraph3D() {
            super(new BorderLayout(0, 4), new Color(26, 32, 45), new Color(18, 22, 32));
            setBorder(new EmptyBorder(8, 10, 8, 10));

            JPanel headerPanel = new JPanel(new BorderLayout());
            headerPanel.setOpaque(false);

            JLabel titleLbl = new JLabel("REAL-TIME LOAD TELEMETRY DYNAMICS (3D MULTI-CHANNEL)");
            titleLbl.setFont(new Font("Segoe UI", Font.BOLD, 12));
            titleLbl.setForeground(new Color(170, 190, 215));
            headerPanel.add(titleLbl, BorderLayout.WEST);

            JPanel legendPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 15, 0));
            legendPanel.setOpaque(false);
            for (int i = 0; i < APPLIANCE_COUNT; i++) {
                JPanel item = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
                item.setOpaque(false);

                JPanel colorBox = new JPanel();
                colorBox.setPreferredSize(new Dimension(10, 10));
                colorBox.setBackground(lineColors[i]);

                JLabel lbl = new JLabel(appliances[i]);
                lbl.setFont(new Font("Segoe UI", Font.BOLD, 10));
                lbl.setForeground(new Color(200, 215, 230));

                item.add(colorBox);
                item.add(lbl);
                legendPanel.add(item);
            }
            headerPanel.add(legendPanel, BorderLayout.EAST);

            add(headerPanel, BorderLayout.NORTH);

            canvas = new GraphCanvas();
            add(canvas, BorderLayout.CENTER);
        }

        private class GraphCanvas extends JPanel {
            GraphCanvas() {
                setOpaque(false);
            }

            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                int ox = 4;
                int oy = 4;
                int w = getWidth() - 8;
                int h = getHeight() - 8;

                if (w <= 0 || h <= 0) {
                    g2.dispose();
                    return;
                }

                g2.setColor(new Color(15, 20, 28));
                g2.fillRect(ox, oy, w, h);

                g2.setColor(new Color(30, 42, 60));
                for (int x = ox; x < ox + w; x += 40) {
                    g2.drawLine(x, oy, x, oy + h);
                }
                for (int y = oy; y < oy + h; y += 25) {
                    g2.drawLine(ox, y, ox + w, y);
                }

                if (powerHistory.isEmpty()) {
                    g2.dispose();
                    return;
                }

                Shape oldClip = g2.getClip();
                g2.setClip(ox, oy, w, h);

                double maxVal = 1600.0;
                int pointsCount = powerHistory.size();
                double stepX = (double) w / (MAX_GRAPH_HISTORY - 1);

                for (int ch = 0; ch < APPLIANCE_COUNT; ch++) {
                    Path2D path = new Path2D.Double();
                    boolean started = false;

                    for (int i = 0; i < pointsCount; i++) {
                        double[] snap = powerHistory.get(i);
                        double val = snap[ch];

                        double px = ox + (i * stepX);
                        double py = oy + h - ((val / maxVal) * h);

                        if (!started) {
                            path.moveTo(px, py);
                            started = true;
                        } else {
                            path.lineTo(px, py);
                        }
                    }

                    g2.setColor(new Color(lineColors[ch].getRed(), lineColors[ch].getGreen(), lineColors[ch].getBlue(), 60));
                    g2.setStroke(new BasicStroke(5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.draw(path);

                    g2.setColor(lineColors[ch]);
                    g2.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.draw(path);
                }

                g2.setClip(oldClip);
                g2.dispose();
            }
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception ignored) {}

            SmartHomeEnergy app = new SmartHomeEnergy();
            app.setVisible(true);
        });
    }
}