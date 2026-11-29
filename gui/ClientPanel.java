package gui;

import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.Locale;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;
import controller.VehicularCloudController;
import model.Job;
import model.SubmissionRequest;
import scheduling.ScheduleEntry;
import scheduling.ScheduleResult;
import javax.swing.SwingUtilities;
import controller.ControllerClient;
import model.RequestStatus;
import model.ServerResponse;

public class ClientPanel extends JPanel {

    private final JTextField clientIdField = new JTextField(22);
    private final JTextField jobIdField = new JTextField(22);

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("MM-dd-uuuu");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("hh:mm a", Locale.US);
    private final DateTimePicker jobAvailability = new DateTimePicker();

    // Common values are suggested, but the combo box remains editable for other valid values.
    private final JComboBox<String> jobDurationField = createEditableNumberCombo(
            "1", "2", "4", "8", "12", "24");

    private final DateTimePicker jobDeadline = new DateTimePicker();

    private final JComboBox<String> priorityField = createEditableNumberCombo(
            "1", "2", "3", "4", "5");

    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{
                    "Job ID",
                    "Client ID",
                    "Duration (hours)",
                    "Priority",
                    "Status"
            }, 0) {

        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };

    private final JTable scheduleTable = new JTable(tableModel);
    private final JLabel jobStatus = new JLabel("Your jobs only. Completion time is shown to the controller.");

    public ClientPanel() {
        setLayout(new BorderLayout(0, 12));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        // Title section.
        JPanel titlePanel = new JPanel(new BorderLayout());
        JLabel title = new JLabel("Submit a Job");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
        titlePanel.add(title, BorderLayout.NORTH);

        titlePanel.add(new JLabel("Enter the job details below. Fields marked * are required."), BorderLayout.SOUTH);
        titlePanel.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
        add(titlePanel, BorderLayout.NORTH);
        // Form fields.
        JPanel fields = FormRows.fields();
        // Add form rows.
        FormRows.addRow(fields, 0, "Client ID *", clientIdField);
        FormRows.addRow(fields, 1, "Job ID *", jobIdField);

        FormRows.addRow(fields, 2, "Job availability date and time *", jobAvailability);
        FormRows.addRow(fields, 3, "Job duration (hours) *", jobDurationField);
        FormRows.addRow(fields, 4, "Job deadline date and time *", jobDeadline);
        FormRows.addRow(fields, 5, "Priority (positive whole number) *", priorityField);
        JLabel hint = new JLabel(
                "Choose dates and times. Suggested duration and priority values are optional; you can type another positive whole number.");
        JPanel form = new JPanel(new BorderLayout(0, 8));
        form.add(fields, BorderLayout.CENTER);
        form.add(hint, BorderLayout.SOUTH);

        // Buttons.
        JButton refresh = new JButton("Refresh schedule");
        refresh.addActionListener(event -> refreshSchedule());
        JButton submit = new JButton("Submit job");
        submit.addActionListener(event -> submitJob(submit));
        JPanel buttons = new JPanel(new GridLayout(1, 2, 8, 0));
        buttons.add(refresh);
        buttons.add(submit);
        JPanel formSection = new JPanel(new BorderLayout(0, 8));
        formSection.add(form, BorderLayout.CENTER);
        formSection.add(buttons, BorderLayout.SOUTH);

        // Schedule table.
        scheduleTable.setFillsViewportHeight(true);
        scheduleTable.setAutoCreateRowSorter(true);
        JScrollPane tableScroll = new JScrollPane(scheduleTable);
        JPanel schedulePanel = new JPanel(new BorderLayout(0, 8));
        JLabel scheduleTitle = new JLabel("Schedule Results");
        scheduleTitle.setFont(scheduleTitle.getFont().deriveFont(Font.BOLD, 16f));
        JPanel scheduleHeading = new JPanel(new BorderLayout(0, 4));
        scheduleHeading.add(scheduleTitle, BorderLayout.NORTH);
        scheduleHeading.add(new JLabel("Jobs are ordered by priority; lower priority numbers run first."), BorderLayout.SOUTH);

        schedulePanel.add(scheduleHeading, BorderLayout.NORTH);
        schedulePanel.add(tableScroll, BorderLayout.CENTER);
        schedulePanel.add(jobStatus, BorderLayout.SOUTH);

        // Main content.
        JPanel content = new JPanel(new BorderLayout(0, 16));
        content.add(formSection, BorderLayout.NORTH);
        content.add(schedulePanel, BorderLayout.CENTER);
        add(content, BorderLayout.CENTER);

        refreshSchedule();
    }

    @Override
    public void addNotify() {
        super.addNotify();
        refreshSchedule();
    }

    // Refresh the schedule using the shared controller.
    private void refreshSchedule() {
        try {
            VehicularCloudController controller = VehicularCloudController.getInstance();
            controller.refreshSavedData();
            ScheduleResult result = controller.scheduleJobs();
            String mine = MainFrame.getCurrentEmail();
            tableModel.setRowCount(0);
            for (ScheduleEntry entry : result.getEntries()) {
                Job job = entry.getJob();
                String ownerEmail = controller.getJobAccountEmail(job.getJobId());
                // A user only sees jobs saved under their own email.
                if (mine != null && !mine.trim().isEmpty()
                        && !mine.trim().equalsIgnoreCase(ownerEmail)) {
                    continue;
                }
                tableModel.addRow(new Object[]{
                        job.getJobId(),
                        job.getClientId(),
                        job.getEstimatedDuration(),
                        job.getPriority(),
                        "ACCEPTED"
                });
            }
        } catch (RuntimeException ex) {
            JOptionPane.showMessageDialog(this, "Could not refresh schedule: " + ex.getMessage(), "Schedule error", JOptionPane.ERROR_MESSAGE);
        }
    }

    // Send the job to the controller. It is not saved until accepted.
    private void submitJob(JButton submitButton) {
        LocalDateTime availabilityTime = jobAvailability.getSelectedDateTime();
        LocalDateTime deadlineTime = jobDeadline.getSelectedDateTime();
        if (availabilityTime == null || deadlineTime == null) {
            JOptionPane.showMessageDialog(this,
                    "Choose a date, hour, and minute for availability and deadline.",
                    "Could not submit job", JOptionPane.ERROR_MESSAGE);
            return;
        }
        ClientSubmit submit = new ClientSubmit(
                clientIdField.getText(),
                jobIdField.getText(),
                availabilityTime.format(DATE_FORMAT),
                comboText(jobDurationField),
                deadlineTime.format(DATE_FORMAT),
                comboText(priorityField),
                availabilityTime.format(TIME_FORMAT),
                deadlineTime.format(TIME_FORMAT)
        );
        try {
            Job job = submit.createJob();
            SubmissionRequest request = SubmissionRequest.forJob(job, MainFrame.getCurrentUser(), MainFrame.getCurrentEmail());
            String submittingEmail = MainFrame.getCurrentEmail();
            ControllerClient client = new ControllerClient();
            submitButton.setEnabled(false);
            jobStatus.setText("Sending job submission to controller...");
            // Socket communication runs in the background.
            Thread submissionThread = new Thread(() -> {
                try {
                    ServerResponse decision = client.submit(request, acknowledgement ->
                            SwingUtilities.invokeLater(() -> {
                                String acknowledgementMessage = "ACKNOWLEDGED: " + acknowledgement.getMessage();
                                // Update the message below the schedule.
                                jobStatus.setText(acknowledgementMessage);
                                // Show the submitted job while the controller reviews it.
                                updateJobRow(job, "PENDING");
                                // Display an acknowledgement popup.
                                JOptionPane.showMessageDialog(
                                        this,
                                        acknowledgementMessage,
                                        "Job Submission Acknowledged",
                                        JOptionPane.INFORMATION_MESSAGE
                                );
                            })
                    );
                    // Display the final controller decision.
                    SwingUtilities.invokeLater(() -> {
                        String title;
                        String message;
                        if (decision.getStatus() == RequestStatus.ACCEPTED) {
                            title = "Job Accepted";
                            message = "Job ID: " + job.getJobId()
                                    + "\nStatus: ACCEPTED"
                                    + "\n\n" + decision.getMessage();
                            clearFields();
                            refreshSchedule();
                            updateJobRow(job, "ACCEPTED");
                            jobStatus.setText("Job " + job.getJobId() + " accepted and saved.");
                        } else if (decision.getStatus() == RequestStatus.REJECTED) {
                            title = "Job Rejected";
                            message = "Job ID: " + job.getJobId()
                                    + "\nStatus: REJECTED"
                                    + "\n\n" + decision.getMessage();

                            updateJobRow(job, "REJECTED");
                            jobStatus.setText("Job " + job.getJobId() + " was rejected.");
                        } else {
                            title = "Submission Error";
                            message = decision.getMessage();
                            updateJobRow(job, "ERROR");
                            jobStatus.setText("Submission error: " + decision.getMessage());
                        }
                        // Store the notification for the original submitter.
                        MainFrame.queueClientNotification(
                                submittingEmail,
                                title,
                                message
                        );
                        submitButton.setEnabled(true);
                    });

                } catch (Exception ex) {
                    System.err.println("Client submission error:");
                    ex.printStackTrace();
                    SwingUtilities.invokeLater(() -> {
                        jobStatus.setText("Could not communicate with controller: " + ex.getMessage());
                        JOptionPane.showMessageDialog(
                                this,
                                ex.getMessage(),
                                "Connection Error",
                                JOptionPane.ERROR_MESSAGE
                        );
                        submitButton.setEnabled(true);
                    });
                }
            }, "job-submission");
            submissionThread.start();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(
                    this,
                    ex.getMessage(),
                    "Could not submit job",
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }

    // Reset the form.
    private void clearFields() {
        clientIdField.setText("");
        jobIdField.setText("");
        jobAvailability.clearSelection();
        clearCombo(jobDurationField);
        jobDeadline.clearSelection();
        clearCombo(priorityField);
    }

    // Gives users common choices while still allowing a custom positive whole number.
    private static JComboBox<String> createEditableNumberCombo(String... suggestedValues) {
        JComboBox<String> combo = new JComboBox<>(suggestedValues);
        combo.setEditable(true);
        combo.setSelectedIndex(-1);
        return combo;
    }

    // Reads either the selected suggestion or the value typed directly into the combo box.
    private static String comboText(JComboBox<String> combo) {
        Object value = combo.getEditor().getItem();
        return value == null ? "" : value.toString().trim();
    }

    private static void clearCombo(JComboBox<String> combo) {
        combo.setSelectedIndex(-1);
        combo.getEditor().setItem("");
    }

    // Add a job to the table or update its existing status.
    private void updateJobRow(Job job, String status) {
        for (int row = 0; row < tableModel.getRowCount(); row++) {
            String existingJobId = tableModel.getValueAt(row, 0).toString();

            if (existingJobId.equals(job.getJobId())) {
                tableModel.setValueAt(status, row, 4);
                return;
            }
        }

        tableModel.addRow(new Object[]{
                job.getJobId(),
                job.getClientId(),
                job.getEstimatedDuration(),
                job.getPriority(),
                status
        });
    }
}