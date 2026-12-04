/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JFrame.java to edit this template
 */
package com.mycompany.clinic_system;
import io.github.cdimascio.dotenv.Dotenv;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.awt.CardLayout;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.security.SecureRandom;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;
import jakarta.mail.PasswordAuthentication;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.nio.CharBuffer;
import javax.swing.JOptionPane;
import com.password4j.Password;
import com.password4j.Hash;
import java.util.Arrays;
/**
 *
 * @author Job Aebraham Parado
 */
public class MainFrame extends javax.swing.JFrame {

    // Auto-refresh state (60 interval so it doenst overload database)
    private javax.swing.Timer autoRefreshTimer;
    private boolean autoRefreshEnabled = false;
    private boolean autoRefreshBusy = false;
    private static final int AUTO_REFRESH_INTERVAL_MS = 60_000;

    Dotenv dotenv = Dotenv.load();
    // database 
    private final String database_URL = dotenv.get("database_URL");
    private final String database_User = dotenv.get("database_User");
    private final String database_Password = dotenv.get("database_Password");

    // smtp 
    private final String smtpHost = dotenv.get("smtp_Host");
    private final String smtpPort = dotenv.get("smtp_Port");
    private final String smtpEmail = dotenv.get("smtp_Email");
    private final String smtpPassword = dotenv.get("smtp_Password");

    private String currentFullName, currentEmail, currentRole ,currentDoctorSpecialization;

    private final java.util.List<Integer> unassignedPatientIds = new java.util.ArrayList<>();
    private final java.util.List<Integer> recepTablePatientIds = new java.util.ArrayList<>();
    private final java.util.List<Integer> doctorTablePatientIds = new java.util.ArrayList<>();
    private javax.swing.table.TableRowSorter<javax.swing.table.DefaultTableModel> recepPatientSorter;
    private javax.swing.table.TableRowSorter<javax.swing.table.DefaultTableModel> doctorPatientSorter;
    private javax.swing.table.TableRowSorter<javax.swing.table.DefaultTableModel> adminPatientSorter;
    private javax.swing.table.TableRowSorter<javax.swing.table.DefaultTableModel> activityLogSorter;
    private javax.swing.table.TableRowSorter<javax.swing.table.DefaultTableModel> feedbackSorter;

    


    /**
     * Creates new form MainFrame
     */
    public MainFrame() {
        initComponents();
    }

    private Connection openConnection() throws SQLException, ClassNotFoundException {
        Class.forName("com.mysql.cj.jdbc.Driver");
        return DriverManager.getConnection(database_URL, database_User, database_Password);
    }

    private void showDatabaseError(Exception e) {
        if (e instanceof ClassNotFoundException) {
            JOptionPane.showMessageDialog(this, "MySQL JDBC Driver not found.");
        } else if (e instanceof SQLException) {
            JOptionPane.showMessageDialog(this, e.getMessage());
        } else {
            JOptionPane.showMessageDialog(this, "Unexpected error: " + e.getMessage());
        }
    }

    private void reloadReceptionistData() {
        javax.swing.table.DefaultTableModel model = (javax.swing.table.DefaultTableModel) tableDoctorsRecep.getModel();
        model.setRowCount(0);

        javax.swing.table.DefaultTableModel model2 = (javax.swing.table.DefaultTableModel) tablePatientListRecep.getModel();
        model2.setRowCount(0);

        String sqlDoctorsTable =
            "SELECT a.fullname, a.doctor_specialization, COUNT(p.patient_id) AS patient_count " +
            "FROM account a " +
            "LEFT JOIN patient p ON p.doctor_assigned = a.fullname " +
            "WHERE a.role = ? " +
            "GROUP BY a.fullname, a.doctor_specialization " +
            "ORDER BY a.fullname ASC";

        String sqlPatientsTable =
            "SELECT patient_id, fullname, gender_age, date_time, doctor_assigned, queue_number, status " +
            "FROM patient";

        String sqlUnassignedPatients =
            "SELECT patient_id, fullname " +
            "FROM patient " +
            "WHERE doctor_assigned IS NULL OR TRIM(doctor_assigned) = '' " +
            "ORDER BY fullname ASC, patient_id ASC";

        String sqlAvailableDoctors =
            "SELECT fullname " +
            "FROM account " +
            "WHERE role = ? AND doctor_specialization IS NOT NULL AND TRIM(doctor_specialization) <> '' " +
            "ORDER BY fullname ASC";

        try {
            try (Connection conn = openConnection();
                PreparedStatement pstmt = conn.prepareStatement(sqlDoctorsTable);
                PreparedStatement pstmt2 = conn.prepareStatement(sqlPatientsTable);
                PreparedStatement pstmt3 = conn.prepareStatement(sqlUnassignedPatients);
                PreparedStatement pstmt4 = conn.prepareStatement(sqlAvailableDoctors);
                ) {

                pstmt.setString(1, "Doctor");

                try (java.sql.ResultSet rs = pstmt.executeQuery()) {
                    while (rs.next()) {
                        String fullname = rs.getString("fullname");
                        String specialization = rs.getString("doctor_specialization");
                        int patientCount = rs.getInt("patient_count");

                        if (specialization == null || specialization.trim().isEmpty()) {
                            specialization = "Not assigned";
                        }

                        model.addRow(new Object[] { fullname, specialization, patientCount });
                    }
                }

                recepTablePatientIds.clear();
                try (java.sql.ResultSet rs2 = pstmt2.executeQuery()) {
                    while (rs2.next()) {
                        int patientId = rs2.getInt("patient_id");
                        String fullname = rs2.getString("fullname");
                        String gender_age = rs2.getString("gender_age");
                        String date_time = rs2.getString("date_time");
                        String doctor_assigned = rs2.getString("doctor_assigned");
                        String queue_number = rs2.getString("queue_number");
                        String status = rs2.getString("status");

                        model2.addRow(new Object[] { fullname, gender_age, date_time, doctor_assigned, queue_number, status});
                        recepTablePatientIds.add(patientId);
                    }
                }

                comboPatientNoDoctor.removeAllItems();
                comboPatientNoDoctor.addItem("Select Patient");
                unassignedPatientIds.clear();
                unassignedPatientIds.add(-1);

                try (java.sql.ResultSet rs3 = pstmt3.executeQuery()) {
                    while (rs3.next()) {
                        int patientId = rs3.getInt("patient_id");
                        String fullname = rs3.getString("fullname");

                        comboPatientNoDoctor.addItem(fullname);
                        unassignedPatientIds.add(patientId);
                    }
                }

                comboAvailableDoctors.removeAllItems();
                comboAvailableDoctors.addItem("Select Doctor");
                pstmt4.setString(1, "Doctor");

                try (java.sql.ResultSet rs4 = pstmt4.executeQuery()) {
                    while (rs4.next()) {
                        comboAvailableDoctors.addItem(rs4.getString("fullname"));
                    }
                }
            }
        } catch (ClassNotFoundException | SQLException e) {
            showDatabaseError(e);
        }
    }

    private void reloadDoctorData() {
        javax.swing.table.DefaultTableModel model = (javax.swing.table.DefaultTableModel) tableDoctorPatientList.getModel();
        model.setRowCount(0);

        if (doctorPatientSorter != null) {
            doctorPatientSorter.setRowFilter(null);
        }

        try(Connection conn = openConnection()) {
            String sql = "SELECT patient_id, fullname, gender_age, date_time, queue_number, status FROM patient WHERE doctor_assigned = ?";
            PreparedStatement pstmt = conn.prepareStatement(sql);

            pstmt.setString(1, currentFullName);

            doctorTablePatientIds.clear();
            try(java.sql.ResultSet rs = pstmt.executeQuery()) {
                while(rs.next()) {
                    int patientId = rs.getInt("patient_id");
                    String fullname = rs.getString("fullname");
                    String gender_age = rs.getString("gender_age");
                    String date_time = rs.getString("date_time");
                    String queue_number = rs.getString("queue_number");
                    String status = rs.getString("status");

                    model.addRow(new Object[] { queue_number, fullname ,gender_age  ,date_time ,status});
                    doctorTablePatientIds.add(patientId);
                }
            }
        } catch (ClassNotFoundException | SQLException e) {
            showDatabaseError(e);
        }
    }


    private void refreshAllDataByRole() {
        if ("Admin".equals(currentRole)) {
            reloadAdminData();
        } else if ("Receptionist".equals(currentRole)) {
            reloadReceptionistData();
        } else if ("Doctor".equals(currentRole)) {
            reloadDoctorData();
        }
    }

    private void runCombinedRefresh() {
        refreshAllDataByRole();
    }

    private void startAutoRefresh() {
        autoRefreshEnabled = true;

        if (autoRefreshTimer != null && autoRefreshTimer.isRunning()) {
            return;
        }

        autoRefreshTimer = new javax.swing.Timer(AUTO_REFRESH_INTERVAL_MS, e -> {
            if (!autoRefreshEnabled || autoRefreshBusy) {
                return;
            }

            autoRefreshBusy = true;
            try {
                runCombinedRefresh();
            } finally {
                autoRefreshBusy = false;
            }
        });

        autoRefreshTimer.setInitialDelay(0);
        autoRefreshTimer.start();
    }

    private void stopAutoRefresh() {
        autoRefreshEnabled = false;

        if (autoRefreshTimer != null) {
            autoRefreshTimer.stop();
            autoRefreshTimer = null;
        }
    }



    // account creation validation
    private boolean accountCreationValidation = false;
    private void validateCreateAccountInputs() {
        String username = fieldUsername.getText().trim();
        String email = fieldEmail.getText().trim();
        char[] password = fieldPassword.getPassword();
        boolean passwordValid = password.length >= 8 && password.length <= 16;
        java.util.Arrays.fill(password  , '\0');

        // simple rules
        boolean usernameValid = username.matches("^[A-Za-z][A-Za-z .'\\-]{3,50}$");
        boolean emailValid = email.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
        


        warningLabelUsername.setText(!username.isEmpty() && !usernameValid ?
        "Full name must be 3-50 chars" : "");

        warningLabelEmail.setText(!email.isEmpty() && !emailValid ?
        "Email format is invalid (example: user@gmail.com" : "");

        warningLabelPassword.setText(password.length > 0 && !passwordValid ?
        "Password must be 8-16 characters" : "");

        accountCreationValidation = (usernameValid && emailValid && passwordValid);
    }
    private boolean validateVerifyInputEmail() {
        String emailToVerify = fieldEmail2.getText().trim();
        String pinInput = fieldPin.getText().trim();

        boolean emailValid = emailToVerify.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
        boolean pinValid = pinInput.length() == 6;

        return (emailValid && pinValid);
    }
    private boolean validateEmailInput() {
        String emailToVerify1 = fieldEmail2.getText().trim();
        boolean emailValid1 = emailToVerify1.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

        return emailValid1;
    }
    private boolean loginValidation() {
        String usernameInput = fieldUsername1.getText().trim();
        char[] passwordInput = fieldPassword1.getPassword();
        boolean passwordInputValid = passwordInput.length >= 8 && passwordInput.length <= 16;
        Arrays.fill(passwordInput, '\0');

        boolean usernameValid = usernameInput.matches("^[A-Za-z][A-Za-z .'\\-]{3,50}$");
        return (usernameValid && passwordInputValid);
    }
    private boolean passwordChangeValidation() {
        char[] oldpassInput = labelOldPass.getPassword();
        char[] newpassInput1 = labelNewPass1.getPassword();
        char[] newpassInput2 = labelNewPass2.getPassword();

        boolean valid = (oldpassInput.length >= 8 && oldpassInput.length <= 16)
                && (newpassInput1.length >= 8 && newpassInput1.length <= 16)
                && (newpassInput2.length >= 8 && newpassInput2.length <= 16);

        Arrays.fill(oldpassInput, '\0');
        Arrays.fill(newpassInput1, '\0');
        Arrays.fill(newpassInput2, '\0');

        return valid;
    }

    // email verification
    private void sendOtpEmail(String recipientEmail, String otp) throws MessagingException {
        Properties properties = new Properties();
        properties.put("mail.smtp.auth", "true");
        properties.put("mail.smtp.starttls.enable", "true");
        properties.put("mail.smtp.host", smtpHost);
        properties.put("mail.smtp.port", smtpPort);
        properties.put("mail.smtp.connectiontimeout", "5000");
        properties.put("mail.smtp.timeout", "5000");
        properties.put("mail.smtp.writetimeout", "5000");

        jakarta.mail.Session session = jakarta.mail.Session.getInstance(properties, new jakarta.mail.Authenticator() {
        @Override
        protected PasswordAuthentication getPasswordAuthentication() {
        return new PasswordAuthentication(smtpEmail, smtpPassword);
        }
        });

        Message message = new MimeMessage(session);
        message.setFrom(new InternetAddress(smtpEmail));
        message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(recipientEmail));
        message.setSubject("Medical Sync OTP Verification");
        message.setText(
        "Welcome to Clinic Sync.\n\n" +
        "Your OTP code is: " + otp + "\n\n" +
        "Enter this code to verify your account."
        );

        Transport.send(message);
    }
   

    // extracts patient id so assignment is always exact
    private int extractPatientIdFromCombo(String comboValue) {
        if(comboValue == null) return -1;

        int dashPos = comboValue.indexOf(" - ");
        if(dashPos <= 0 ) return -1;

        String idPart = comboValue.substring(0,dashPos).trim();
        try {
            return Integer.parseInt(idPart);
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    private void reloadAccountsAdminData() {
        javax.swing.table.DefaultTableModel model =
        (javax.swing.table.DefaultTableModel) tableAccount.getModel();
        model.setRowCount(0);

        String sql = "SELECT fullname, email, role, is_approved " +
        "FROM account " +
        "WHERE role <> ? " +
        "ORDER BY fullname ASC";

        try {
            try (Connection conn = openConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql)) {

                pstmt.setString(1, "Admin");

                try (java.sql.ResultSet rs = pstmt.executeQuery()) {
                    while (rs.next()) {
                        String username = rs.getString("fullname");
                        String email = rs.getString("email");
                        String role = rs.getString("role");
                        String isApproved = rs.getString("is_approved");

                        model.addRow(new Object[] { username, email, role, isApproved });
                    }
                }

            }

        } catch (ClassNotFoundException e) {
            JOptionPane.showMessageDialog(this, "MySQL JDBC Driver not found.");
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, e.getMessage());
        }
    }

    private void reloadDoctorsAdminData() {
        javax.swing.table.DefaultTableModel model =
        (javax.swing.table.DefaultTableModel) tableAccount1.getModel();
        model.setRowCount(0);

        String sql = "SELECT fullname, email, doctor_specialization " +
        "FROM account " +
        "WHERE role = ? " +
        "ORDER BY fullname ASC";

        try {
            try (Connection conn = openConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql)) {

                pstmt.setString(1, "Doctor");

                try (java.sql.ResultSet rs = pstmt.executeQuery()) {
                    while (rs.next()) {
                        String username = rs.getString("fullname");
                        String email = rs.getString("email");
                        String specialization = rs.getString("doctor_specialization");

                        if (specialization == null || specialization.trim().isEmpty()) {
                            specialization = "Not Assigned";
                        }

                        model.addRow(new Object[] { username, email, specialization });
                    }
                }
            }

        } catch (ClassNotFoundException e) {
            JOptionPane.showMessageDialog(this, "MySQL JDBC Driver not found.");
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, e.getMessage());
        }
    }

    private void reloadActivityLogsAdminData() {
        javax.swing.table.DefaultTableModel model =
            (javax.swing.table.DefaultTableModel) tableActivityLog.getModel();
        model.setRowCount(0);

        String sql = "SELECT fullname, action, date_time FROM activity_log ORDER BY log_id DESC";

        try {
            try (Connection conn = openConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql);
                java.sql.ResultSet rs = pstmt.executeQuery()) {

                while (rs.next()) {
                    String fullname = rs.getString("fullname");
                    String action = rs.getString("action");
                    String dateTime = rs.getString("date_time");

                    model.addRow(new Object[] { fullname, action, dateTime });
                }
            }
        } catch (ClassNotFoundException | SQLException e) {
            showDatabaseError(e);
        }
    }

    private void reloadPatientListAdminData() {
        javax.swing.table.DefaultTableModel model =
            (javax.swing.table.DefaultTableModel) patientListAdmin.getModel();
        model.setRowCount(0);

        String sql = "SELECT fullname, gender_age, date_time, doctor_assigned, queue_number, status " +
                     "FROM patient ORDER BY patient_id DESC";

        try {
            try (Connection conn = openConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql);
                java.sql.ResultSet rs = pstmt.executeQuery()) {

                while (rs.next()) {
                    String fullname = rs.getString("fullname");
                    String genderAge = rs.getString("gender_age");
                    String dateTime = rs.getString("date_time");
                    String doctorAssigned = rs.getString("doctor_assigned");
                    String queueNumber = rs.getString("queue_number");
                    String status = rs.getString("status");

                    model.addRow(new Object[] {
                        fullname,
                        genderAge,
                        dateTime,
                        doctorAssigned,
                        queueNumber,
                        status
                    });
                }
            }
        } catch (ClassNotFoundException | SQLException e) {
            showDatabaseError(e);
        }
    }

    private void reloadFeedbacksAdminData() {
        javax.swing.table.DefaultTableModel model = (javax.swing.table.DefaultTableModel) tableFeedbacks.getModel();
        model.setRowCount(0);

        String sql = "SELECT fullname, message, date_time FROM feedback ORDER BY feedback_id DESC";

        try {
            try (Connection conn = openConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql);
                java.sql.ResultSet rs = pstmt.executeQuery()) {

                while (rs.next()) {
                    String fullname = rs.getString("fullname");
                    String message = rs.getString("message");
                    String dateTime = rs.getString("date_time");

                    model.addRow(new Object[] { fullname, message, dateTime });
                }
            }
        } catch (ClassNotFoundException | SQLException e) {
            showDatabaseError(e);
        }
    }

    private void reloadAdminData() {
        reloadAccountsAdminData();
        reloadDoctorsAdminData();
        reloadActivityLogsAdminData();
        reloadPatientListAdminData();
        reloadFeedbacksAdminData();
    }


    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        mainPanel = new javax.swing.JPanel();
        loginPage = new javax.swing.JPanel();
        imgButtonDesign1 = new javax.swing.JButton();
        labelClinicSync = new javax.swing.JLabel();
        jLabel2 = new javax.swing.JLabel();
        fieldUsername1 = new javax.swing.JTextField();
        jLabel4 = new javax.swing.JLabel();
        fieldPassword1 = new javax.swing.JPasswordField();
        btnShowPassword = new javax.swing.JRadioButton();
        btnLogin = new javax.swing.JButton();
        btnCreateAccount1 = new javax.swing.JButton();
        createPage = new javax.swing.JPanel();
        lableCreateAccount = new javax.swing.JLabel();
        btnMyCreateAccount = new javax.swing.JButton();
        jLabel6 = new javax.swing.JLabel();
        jLabel7 = new javax.swing.JLabel();
        fieldAccountType = new javax.swing.JComboBox<>();
        btnShowPassword1 = new javax.swing.JRadioButton();
        fieldPassword = new javax.swing.JPasswordField();
        imgButton1 = new javax.swing.JButton();
        fieldUsername = new javax.swing.JTextField();
        warningLabelUsername = new javax.swing.JLabel();
        labelEmail = new javax.swing.JLabel();
        fieldEmail = new javax.swing.JTextField();
        warningLabelEmail = new javax.swing.JLabel();
        warningLabelPassword = new javax.swing.JLabel();
        backToLoginBtn = new javax.swing.JButton();
        btnVerifyEmail = new javax.swing.JButton();
        labelEmail2 = new javax.swing.JLabel();
        verifyEmail = new javax.swing.JPanel();
        lableCreateAccount1 = new javax.swing.JLabel();
        imgButton2 = new javax.swing.JButton();
        labelEmail1 = new javax.swing.JLabel();
        fieldPin = new javax.swing.JTextField();
        jLabel8 = new javax.swing.JLabel();
        btnVefiryEmail1 = new javax.swing.JButton();
        fieldEmail2 = new javax.swing.JTextField();
        btnResendVerificationCode = new javax.swing.JButton();
        btnBackToCreateAccount = new javax.swing.JButton();
        adminDashBoard = new javax.swing.JPanel();
        imgButton3 = new javax.swing.JButton();
        labelHomePageAdmin = new javax.swing.JLabel();
        jTabbedPane1 = new javax.swing.JTabbedPane();
        accounts = new javax.swing.JPanel();
        jScrollPane1 = new javax.swing.JScrollPane();
        tableAccount = new javax.swing.JTable();
        jlabel = new javax.swing.JLabel();
        searchAccountfield1 = new javax.swing.JTextField();
        jlabel1 = new javax.swing.JLabel();
        btnSearch1 = new javax.swing.JButton();
        btnApproveAccount = new javax.swing.JButton();
        jlabel7 = new javax.swing.JLabel();
        jlabel8 = new javax.swing.JLabel();
        jlabel9 = new javax.swing.JLabel();
        jlabel10 = new javax.swing.JLabel();
        btnRejectAccount = new javax.swing.JButton();
        jlabel15 = new javax.swing.JLabel();
        jlabel16 = new javax.swing.JLabel();
        btnDeleteAccount = new javax.swing.JButton();
        btnClear1 = new javax.swing.JButton();
        doctors = new javax.swing.JPanel();
        jScrollPane2 = new javax.swing.JScrollPane();
        tableAccount1 = new javax.swing.JTable();
        jlabel3 = new javax.swing.JLabel();
        searchDoctorField = new javax.swing.JTextField();
        btnSearch = new javax.swing.JButton();
        jlabel4 = new javax.swing.JLabel();
        btnAssignSpecialization = new javax.swing.JButton();
        comboSpecialization = new javax.swing.JComboBox<>();
        jlabel5 = new javax.swing.JLabel();
        jlabel6 = new javax.swing.JLabel();
        btnClear2 = new javax.swing.JButton();
        receptionist = new javax.swing.JPanel();
        jScrollPane3 = new javax.swing.JScrollPane();
        patientListAdmin = new javax.swing.JTable();
        jlabel11 = new javax.swing.JLabel();
        fieldSearchPatient = new javax.swing.JTextField();
        btnSearchFullNamePatient = new javax.swing.JButton();
        jlabel12 = new javax.swing.JLabel();
        btnClearPatientSearchFullName = new javax.swing.JButton();
        patientList = new javax.swing.JPanel();
        jScrollPane4 = new javax.swing.JScrollPane();
        tableActivityLog = new javax.swing.JTable();
        jlabel13 = new javax.swing.JLabel();
        fieldSearchActivityLog = new javax.swing.JTextField();
        btnSearchFullNameActivityLog = new javax.swing.JButton();
        jlabel14 = new javax.swing.JLabel();
        btnClearFullNameActivityLog = new javax.swing.JButton();
        jPanel1 = new javax.swing.JPanel();
        jlabel19 = new javax.swing.JLabel();
        fieldSearchFullNameFeedback = new javax.swing.JTextField();
        btnSearchFullNameFeedback = new javax.swing.JButton();
        jScrollPane8 = new javax.swing.JScrollPane();
        tableFeedbacks = new javax.swing.JTable();
        jlabel20 = new javax.swing.JLabel();
        btnClearFullNameSearchFeedback = new javax.swing.JButton();
        btnViewFullFeedback = new javax.swing.JButton();
        jlabel2 = new javax.swing.JLabel();
        btnAdminSettings = new javax.swing.JButton();
        receptionistDashBoard = new javax.swing.JPanel();
        imgButton4 = new javax.swing.JButton();
        labelReceptionistHomePage = new javax.swing.JLabel();
        jTabbedPane2 = new javax.swing.JTabbedPane();
        addpatient = new javax.swing.JPanel();
        jScrollPane5 = new javax.swing.JScrollPane();
        tableDoctorsRecep = new javax.swing.JTable();
        jlabel33 = new javax.swing.JLabel();
        jlabel35 = new javax.swing.JLabel();
        jlabel36 = new javax.swing.JLabel();
        fieldPatientFullname = new javax.swing.JTextField();
        jlabel37 = new javax.swing.JLabel();
        comboPatientGender = new javax.swing.JComboBox<>();
        jlabel38 = new javax.swing.JLabel();
        btnRegisterPatient = new javax.swing.JButton();
        jlabel39 = new javax.swing.JLabel();
        jlabel40 = new javax.swing.JLabel();
        comboPatientNoDoctor = new javax.swing.JComboBox<>();
        comboAvailableDoctors = new javax.swing.JComboBox<>();
        jlabel41 = new javax.swing.JLabel();
        jlabel42 = new javax.swing.JLabel();
        btnAssignPatient = new javax.swing.JButton();
        jlabel45 = new javax.swing.JLabel();
        fieldIntakeNotes = new javax.swing.JTextField();
        imgButton7 = new javax.swing.JButton();
        fieldPatientAge = new javax.swing.JTextField();
        btnPlusAge = new javax.swing.JButton();
        btnMinusAge = new javax.swing.JButton();
        patientlist1 = new javax.swing.JPanel();
        jScrollPane6 = new javax.swing.JScrollPane();
        tablePatientListRecep = new javax.swing.JTable();
        jlabel43 = new javax.swing.JLabel();
        btnDeletePatientRecep = new javax.swing.JButton();
        btnViewMyIntakeNotesFromSelectedPatient = new javax.swing.JButton();
        jlabel17 = new javax.swing.JLabel();
        fieldSearchPatientUserName = new javax.swing.JTextField();
        btnSearchPatientUserNameAlterTable = new javax.swing.JButton();
        btnClear3 = new javax.swing.JButton();
        btnRecepSettings = new javax.swing.JButton();
        jlabel34 = new javax.swing.JLabel();
        doctorDashBoard = new javax.swing.JPanel();
        imgButton6 = new javax.swing.JButton();
        labelWelcomeDoctor = new javax.swing.JLabel();
        jTabbedPane3 = new javax.swing.JTabbedPane();
        addpatient1 = new javax.swing.JPanel();
        jlabel44 = new javax.swing.JLabel();
        jlabel46 = new javax.swing.JLabel();
        jScrollPane7 = new javax.swing.JScrollPane();
        tableDoctorPatientList = new javax.swing.JTable();
        btnDeletePatient = new javax.swing.JButton();
        jlabel47 = new javax.swing.JLabel();
        jlabel48 = new javax.swing.JLabel();
        btnAddNotes = new javax.swing.JButton();
        btwViewnotes = new javax.swing.JButton();
        jlabel50 = new javax.swing.JLabel();
        btnChangePatientStatusAsDoctor = new javax.swing.JButton();
        comboPatientStatus = new javax.swing.JComboBox<>();
        jlabel51 = new javax.swing.JLabel();
        btnViewReceptionistNotes = new javax.swing.JButton();
        jlabel18 = new javax.swing.JLabel();
        fieldPatientFullNameDoctor = new javax.swing.JTextField();
        btnSearch2 = new javax.swing.JButton();
        btnClear = new javax.swing.JButton();
        btnSettingsDoctor = new javax.swing.JButton();
        jlabel54 = new javax.swing.JLabel();
        labelDoctorSpecialization = new javax.swing.JLabel();
        settingsPage = new javax.swing.JPanel();
        imgButton5 = new javax.swing.JButton();
        jLabel1 = new javax.swing.JLabel();
        btnBack = new javax.swing.JButton();
        btnLogOut = new javax.swing.JButton();
        jLabel3 = new javax.swing.JLabel();
        jLabel5 = new javax.swing.JLabel();
        labelUsernameSettings = new javax.swing.JTextField();
        jLabel9 = new javax.swing.JLabel();
        labelEmailSettigns = new javax.swing.JTextField();
        jLabel10 = new javax.swing.JLabel();
        labelAccountRoleSettings = new javax.swing.JTextField();
        jLabel11 = new javax.swing.JLabel();
        jLabel12 = new javax.swing.JLabel();
        jLabel13 = new javax.swing.JLabel();
        jLabel14 = new javax.swing.JLabel();
        jLabel15 = new javax.swing.JLabel();
        btnFeedBack = new javax.swing.JButton();
        jLabel16 = new javax.swing.JLabel();
        btnChangePassword = new javax.swing.JButton();
        radioShowPassword = new javax.swing.JRadioButton();
        labelOldPass = new javax.swing.JPasswordField();
        labelNewPass2 = new javax.swing.JPasswordField();
        labelNewPass1 = new javax.swing.JPasswordField();

        setDefaultCloseOperation(javax.swing.WindowConstants.EXIT_ON_CLOSE);
        setTitle("Clinic Qeue Manager");
        setResizable(false);

        mainPanel.setBorder(javax.swing.BorderFactory.createBevelBorder(javax.swing.border.BevelBorder.RAISED));
        mainPanel.setLayout(new java.awt.CardLayout());

        imgButtonDesign1.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        imgButtonDesign1.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/mycompany/clinic_system/resources/clinic.png"))); // NOI18N
        imgButtonDesign1.setBorderPainted(false);
        imgButtonDesign1.setContentAreaFilled(false);
        imgButtonDesign1.setFocusable(false);
        imgButtonDesign1.setPreferredSize(new java.awt.Dimension(200, 200));

        labelClinicSync.setBackground(new java.awt.Color(0, 0, 0));
        labelClinicSync.setFont(new java.awt.Font("Segoe UI", 1, 24)); // NOI18N
        labelClinicSync.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        labelClinicSync.setText("Clinic Sync");

        jLabel2.setBackground(new java.awt.Color(51, 51, 51));
        jLabel2.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        jLabel2.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jLabel2.setText("Full Name:");

        fieldUsername1.setColumns(20);
        fieldUsername1.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        fieldUsername1.setBorder(javax.swing.BorderFactory.createBevelBorder(javax.swing.border.BevelBorder.RAISED, java.awt.Color.white, java.awt.Color.white, java.awt.Color.black, java.awt.Color.black));

        jLabel4.setBackground(new java.awt.Color(51, 51, 51));
        jLabel4.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        jLabel4.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jLabel4.setText("Password:");

        fieldPassword1.setColumns(20);
        fieldPassword1.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        fieldPassword1.setBorder(javax.swing.BorderFactory.createBevelBorder(javax.swing.border.BevelBorder.RAISED, java.awt.Color.white, java.awt.Color.white, java.awt.Color.black, java.awt.Color.black));

        btnShowPassword.setBackground(new java.awt.Color(255, 255, 255));
        btnShowPassword.setFont(new java.awt.Font("Tahoma", 1, 14)); // NOI18N
        btnShowPassword.setText("Show Password");
        btnShowPassword.setBorder(javax.swing.BorderFactory.createBevelBorder(javax.swing.border.BevelBorder.RAISED));
        btnShowPassword.setContentAreaFilled(false);
        btnShowPassword.setFocusable(false);
        btnShowPassword.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnShowPasswordActionPerformed(evt);
            }
        });

        btnLogin.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        btnLogin.setText("Login");
        btnLogin.setFocusable(false);
        btnLogin.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnLoginActionPerformed(evt);
            }
        });

        btnCreateAccount1.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        btnCreateAccount1.setText("Create Account");
        btnCreateAccount1.setFocusable(false);
        btnCreateAccount1.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnCreateAccount1ActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout loginPageLayout = new javax.swing.GroupLayout(loginPage);
        loginPage.setLayout(loginPageLayout);
        loginPageLayout.setHorizontalGroup(
            loginPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, loginPageLayout.createSequentialGroup()
                .addContainerGap(307, Short.MAX_VALUE)
                .addGroup(loginPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, loginPageLayout.createSequentialGroup()
                        .addGroup(loginPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                            .addComponent(jLabel2, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addComponent(jLabel4, javax.swing.GroupLayout.PREFERRED_SIZE, 100, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGap(18, 18, 18)
                        .addGroup(loginPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                            .addGroup(loginPageLayout.createSequentialGroup()
                                .addComponent(imgButtonDesign1, javax.swing.GroupLayout.PREFERRED_SIZE, 100, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addGap(18, 18, 18)
                                .addComponent(labelClinicSync, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                            .addComponent(fieldPassword1)
                            .addComponent(fieldUsername1, javax.swing.GroupLayout.PREFERRED_SIZE, 371, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGap(18, 18, 18)
                        .addComponent(btnShowPassword, javax.swing.GroupLayout.PREFERRED_SIZE, 142, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, loginPageLayout.createSequentialGroup()
                        .addGroup(loginPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                            .addComponent(btnCreateAccount1, javax.swing.GroupLayout.PREFERRED_SIZE, 150, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(btnLogin, javax.swing.GroupLayout.PREFERRED_SIZE, 150, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGap(259, 259, 259)))
                .addGap(270, 270, 270))
        );
        loginPageLayout.setVerticalGroup(
            loginPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(loginPageLayout.createSequentialGroup()
                .addGap(195, 195, 195)
                .addGroup(loginPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                    .addComponent(imgButtonDesign1, javax.swing.GroupLayout.PREFERRED_SIZE, 110, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(labelClinicSync, javax.swing.GroupLayout.PREFERRED_SIZE, 101, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(67, 67, 67)
                .addGroup(loginPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(fieldUsername1, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(jLabel2, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED, 13, Short.MAX_VALUE)
                .addGroup(loginPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(fieldPassword1, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(btnShowPassword, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(jLabel4, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(18, 18, 18)
                .addComponent(btnLogin, javax.swing.GroupLayout.PREFERRED_SIZE, 50, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(18, 18, 18)
                .addComponent(btnCreateAccount1, javax.swing.GroupLayout.PREFERRED_SIZE, 50, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(236, 236, 236))
        );

        mainPanel.add(loginPage, "loginPage");

        lableCreateAccount.setFont(new java.awt.Font("Segoe UI", 1, 36)); // NOI18N
        lableCreateAccount.setForeground(new java.awt.Color(51, 51, 51));
        lableCreateAccount.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        lableCreateAccount.setText("Create Your Account");

        btnMyCreateAccount.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        btnMyCreateAccount.setText("Create My Account");
        btnMyCreateAccount.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnMyCreateAccountActionPerformed(evt);
            }
        });

        jLabel6.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        jLabel6.setForeground(new java.awt.Color(51, 51, 51));
        jLabel6.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jLabel6.setText("Password:");

        jLabel7.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        jLabel7.setForeground(new java.awt.Color(51, 51, 51));
        jLabel7.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jLabel7.setText("Account Type:");

        fieldAccountType.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        fieldAccountType.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Receptionist", "Doctor" }));

        btnShowPassword1.setBackground(new java.awt.Color(255, 255, 255));
        btnShowPassword1.setFont(new java.awt.Font("Tahoma", 1, 14)); // NOI18N
        btnShowPassword1.setText("Show Password");
        btnShowPassword1.setBorder(null);
        btnShowPassword1.setContentAreaFilled(false);
        btnShowPassword1.setFocusable(false);
        btnShowPassword1.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnShowPassword1ActionPerformed(evt);
            }
        });

        fieldPassword.setColumns(20);
        fieldPassword.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        fieldPassword.setBorder(javax.swing.BorderFactory.createBevelBorder(javax.swing.border.BevelBorder.RAISED, java.awt.Color.white, java.awt.Color.white, new java.awt.Color(0, 0, 0), new java.awt.Color(0, 0, 0)));
        fieldPassword.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyReleased(java.awt.event.KeyEvent evt) {
                fieldPasswordKeyReleased(evt);
            }
        });

        imgButton1.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        imgButton1.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/mycompany/clinic_system/resources/user.png"))); // NOI18N
        imgButton1.setBorderPainted(false);
        imgButton1.setContentAreaFilled(false);
        imgButton1.setFocusable(false);

        fieldUsername.setColumns(20);
        fieldUsername.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        fieldUsername.setBorder(javax.swing.BorderFactory.createBevelBorder(javax.swing.border.BevelBorder.RAISED, java.awt.Color.white, java.awt.Color.white, new java.awt.Color(0, 0, 0), new java.awt.Color(0, 0, 0)));
        fieldUsername.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyReleased(java.awt.event.KeyEvent evt) {
                fieldUsernameKeyReleased(evt);
            }
        });

        warningLabelUsername.setFont(new java.awt.Font("Segoe UI", 0, 14)); // NOI18N
        warningLabelUsername.setForeground(new java.awt.Color(255, 51, 51));
        warningLabelUsername.setToolTipText("");

        labelEmail.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        labelEmail.setForeground(new java.awt.Color(51, 51, 51));
        labelEmail.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        labelEmail.setText("Full Name:");

        fieldEmail.setColumns(20);
        fieldEmail.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        fieldEmail.setBorder(javax.swing.BorderFactory.createBevelBorder(javax.swing.border.BevelBorder.RAISED, java.awt.Color.white, java.awt.Color.white, new java.awt.Color(0, 0, 0), new java.awt.Color(0, 0, 0)));
        fieldEmail.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyReleased(java.awt.event.KeyEvent evt) {
                fieldEmailKeyReleased(evt);
            }
        });

        warningLabelEmail.setFont(new java.awt.Font("Segoe UI", 0, 14)); // NOI18N
        warningLabelEmail.setForeground(new java.awt.Color(255, 51, 51));

        warningLabelPassword.setFont(new java.awt.Font("Segoe UI", 0, 14)); // NOI18N
        warningLabelPassword.setForeground(new java.awt.Color(255, 51, 51));

        backToLoginBtn.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        backToLoginBtn.setText("Back");
        backToLoginBtn.setFocusable(false);
        backToLoginBtn.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                backToLoginBtnActionPerformed(evt);
            }
        });

        btnVerifyEmail.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        btnVerifyEmail.setText("Verify Account Email");
        btnVerifyEmail.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnVerifyEmailActionPerformed(evt);
            }
        });

        labelEmail2.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        labelEmail2.setForeground(new java.awt.Color(51, 51, 51));
        labelEmail2.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        labelEmail2.setText("Email:");

        javax.swing.GroupLayout createPageLayout = new javax.swing.GroupLayout(createPage);
        createPage.setLayout(createPageLayout);
        createPageLayout.setHorizontalGroup(
            createPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(createPageLayout.createSequentialGroup()
                .addContainerGap()
                .addGroup(createPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(createPageLayout.createSequentialGroup()
                        .addComponent(backToLoginBtn, javax.swing.GroupLayout.PREFERRED_SIZE, 124, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 922, Short.MAX_VALUE)
                        .addComponent(btnVerifyEmail)
                        .addContainerGap())
                    .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, createPageLayout.createSequentialGroup()
                        .addGap(0, 0, Short.MAX_VALUE)
                        .addGroup(createPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, createPageLayout.createSequentialGroup()
                                .addComponent(btnMyCreateAccount, javax.swing.GroupLayout.PREFERRED_SIZE, 160, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addGap(527, 527, 527))
                            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, createPageLayout.createSequentialGroup()
                                .addGroup(createPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING, false)
                                    .addComponent(jLabel7, javax.swing.GroupLayout.DEFAULT_SIZE, 114, Short.MAX_VALUE)
                                    .addComponent(jLabel6, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                                    .addComponent(labelEmail, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                                    .addComponent(labelEmail2, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                                .addGap(18, 18, 18)
                                .addGroup(createPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                    .addComponent(lableCreateAccount, javax.swing.GroupLayout.PREFERRED_SIZE, 350, javax.swing.GroupLayout.PREFERRED_SIZE)
                                    .addGroup(createPageLayout.createSequentialGroup()
                                        .addGap(115, 115, 115)
                                        .addComponent(imgButton1))
                                    .addGroup(createPageLayout.createSequentialGroup()
                                        .addGap(38, 38, 38)
                                        .addGroup(createPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING, false)
                                            .addComponent(warningLabelPassword, javax.swing.GroupLayout.Alignment.LEADING, javax.swing.GroupLayout.DEFAULT_SIZE, 350, Short.MAX_VALUE)
                                            .addComponent(warningLabelEmail, javax.swing.GroupLayout.Alignment.LEADING, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                                            .addComponent(warningLabelUsername, javax.swing.GroupLayout.Alignment.LEADING, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)))
                                    .addComponent(fieldEmail, javax.swing.GroupLayout.PREFERRED_SIZE, 360, javax.swing.GroupLayout.PREFERRED_SIZE)
                                    .addGroup(createPageLayout.createSequentialGroup()
                                        .addComponent(fieldPassword, javax.swing.GroupLayout.PREFERRED_SIZE, 360, javax.swing.GroupLayout.PREFERRED_SIZE)
                                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                        .addComponent(btnShowPassword1))
                                    .addComponent(fieldAccountType, javax.swing.GroupLayout.PREFERRED_SIZE, 360, javax.swing.GroupLayout.PREFERRED_SIZE)
                                    .addComponent(fieldUsername, javax.swing.GroupLayout.PREFERRED_SIZE, 360, javax.swing.GroupLayout.PREFERRED_SIZE))
                                .addGap(273, 273, 273))))))
        );
        createPageLayout.setVerticalGroup(
            createPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(createPageLayout.createSequentialGroup()
                .addGap(67, 67, 67)
                .addComponent(lableCreateAccount)
                .addGap(36, 36, 36)
                .addComponent(imgButton1)
                .addGap(48, 48, 48)
                .addGroup(createPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(fieldUsername, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(labelEmail, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(createPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                    .addGroup(createPageLayout.createSequentialGroup()
                        .addComponent(warningLabelUsername, javax.swing.GroupLayout.PREFERRED_SIZE, 20, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(57, 57, 57)
                        .addComponent(warningLabelEmail, javax.swing.GroupLayout.PREFERRED_SIZE, 20, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(57, 57, 57)
                        .addComponent(warningLabelPassword, javax.swing.GroupLayout.PREFERRED_SIZE, 20, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(51, 51, 51))
                    .addGroup(createPageLayout.createSequentialGroup()
                        .addGroup(createPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(fieldEmail, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(labelEmail2, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGap(32, 32, 32)
                        .addGroup(createPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jLabel6, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(fieldPassword, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(btnShowPassword1, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGap(32, 32, 32)
                        .addGroup(createPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jLabel7, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(fieldAccountType, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE))))
                .addGap(44, 44, 44)
                .addComponent(btnMyCreateAccount, javax.swing.GroupLayout.PREFERRED_SIZE, 50, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 115, Short.MAX_VALUE)
                .addGroup(createPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(backToLoginBtn, javax.swing.GroupLayout.PREFERRED_SIZE, 50, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(btnVerifyEmail, javax.swing.GroupLayout.PREFERRED_SIZE, 50, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addContainerGap())
        );

        mainPanel.add(createPage, "createPage");

        lableCreateAccount1.setFont(new java.awt.Font("Segoe UI", 1, 36)); // NOI18N
        lableCreateAccount1.setForeground(new java.awt.Color(51, 51, 51));
        lableCreateAccount1.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        lableCreateAccount1.setText("Verify Account Email");

        imgButton2.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        imgButton2.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/mycompany/clinic_system/resources/user.png"))); // NOI18N
        imgButton2.setBorderPainted(false);
        imgButton2.setContentAreaFilled(false);
        imgButton2.setFocusable(false);

        labelEmail1.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        labelEmail1.setForeground(new java.awt.Color(51, 51, 51));
        labelEmail1.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        labelEmail1.setText("Email:");

        fieldPin.setColumns(20);
        fieldPin.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        fieldPin.setBorder(javax.swing.BorderFactory.createBevelBorder(javax.swing.border.BevelBorder.RAISED, java.awt.Color.white, java.awt.Color.white, new java.awt.Color(0, 0, 0), new java.awt.Color(0, 0, 0)));

        jLabel8.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        jLabel8.setForeground(new java.awt.Color(51, 51, 51));
        jLabel8.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jLabel8.setText("OTP(6 PINS):");

        btnVefiryEmail1.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        btnVefiryEmail1.setText("Verify Account Email");
        btnVefiryEmail1.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnVefiryEmail1ActionPerformed(evt);
            }
        });

        fieldEmail2.setColumns(20);
        fieldEmail2.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        fieldEmail2.setBorder(javax.swing.BorderFactory.createBevelBorder(javax.swing.border.BevelBorder.RAISED, java.awt.Color.white, java.awt.Color.white, new java.awt.Color(0, 0, 0), new java.awt.Color(0, 0, 0)));

        btnResendVerificationCode.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        btnResendVerificationCode.setText("Resend Code");
        btnResendVerificationCode.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnResendVerificationCodeActionPerformed(evt);
            }
        });

        btnBackToCreateAccount.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        btnBackToCreateAccount.setText("Back");
        btnBackToCreateAccount.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnBackToCreateAccountActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout verifyEmailLayout = new javax.swing.GroupLayout(verifyEmail);
        verifyEmail.setLayout(verifyEmailLayout);
        verifyEmailLayout.setHorizontalGroup(
            verifyEmailLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(verifyEmailLayout.createSequentialGroup()
                .addContainerGap()
                .addComponent(btnBackToCreateAccount, javax.swing.GroupLayout.PREFERRED_SIZE, 115, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap(1105, Short.MAX_VALUE))
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, verifyEmailLayout.createSequentialGroup()
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGroup(verifyEmailLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(verifyEmailLayout.createSequentialGroup()
                        .addGroup(verifyEmailLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING, false)
                            .addComponent(labelEmail1, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addComponent(jLabel8, javax.swing.GroupLayout.PREFERRED_SIZE, 90, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addGroup(verifyEmailLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(fieldPin, javax.swing.GroupLayout.PREFERRED_SIZE, 301, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addGroup(verifyEmailLayout.createSequentialGroup()
                                .addComponent(fieldEmail2, javax.swing.GroupLayout.PREFERRED_SIZE, 301, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addGap(18, 18, 18)
                                .addComponent(btnResendVerificationCode))))
                    .addGroup(verifyEmailLayout.createSequentialGroup()
                        .addGap(49, 49, 49)
                        .addComponent(lableCreateAccount1, javax.swing.GroupLayout.PREFERRED_SIZE, 375, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addGroup(verifyEmailLayout.createSequentialGroup()
                        .addGap(184, 184, 184)
                        .addComponent(imgButton2))
                    .addGroup(verifyEmailLayout.createSequentialGroup()
                        .addGap(152, 152, 152)
                        .addComponent(btnVefiryEmail1, javax.swing.GroupLayout.PREFERRED_SIZE, 195, javax.swing.GroupLayout.PREFERRED_SIZE)))
                .addGap(326, 326, 326))
        );
        verifyEmailLayout.setVerticalGroup(
            verifyEmailLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(verifyEmailLayout.createSequentialGroup()
                .addContainerGap()
                .addComponent(btnBackToCreateAccount, javax.swing.GroupLayout.PREFERRED_SIZE, 50, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(120, 120, 120)
                .addComponent(lableCreateAccount1)
                .addGap(18, 18, 18)
                .addComponent(imgButton2)
                .addGap(39, 39, 39)
                .addGroup(verifyEmailLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(labelEmail1, javax.swing.GroupLayout.PREFERRED_SIZE, 49, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(fieldEmail2, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(btnResendVerificationCode, javax.swing.GroupLayout.PREFERRED_SIZE, 49, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(18, 18, 18)
                .addGroup(verifyEmailLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel8, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(fieldPin, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(38, 38, 38)
                .addComponent(btnVefiryEmail1, javax.swing.GroupLayout.PREFERRED_SIZE, 50, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap(259, Short.MAX_VALUE))
        );

        mainPanel.add(verifyEmail, "verifyEmail");

        adminDashBoard.setFocusable(false);

        imgButton3.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        imgButton3.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/mycompany/clinic_system/resources/admin.png"))); // NOI18N
        imgButton3.setBorderPainted(false);
        imgButton3.setContentAreaFilled(false);
        imgButton3.setFocusable(false);

        labelHomePageAdmin.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        labelHomePageAdmin.setForeground(new java.awt.Color(51, 51, 51));
        labelHomePageAdmin.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        labelHomePageAdmin.setText("Welcome");

        jTabbedPane1.setFocusable(false);
        jTabbedPane1.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        tableAccount.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "Full Name", "Email", "Role", "Account Approved"
            }
        ) {
            Class[] types = new Class [] {
                java.lang.String.class, java.lang.String.class, java.lang.String.class, java.lang.String.class
            };
            boolean[] canEdit = new boolean [] {
                false, false, false, false
            };

            public Class getColumnClass(int columnIndex) {
                return types [columnIndex];
            }

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        tableAccount.setAutoResizeMode(javax.swing.JTable.AUTO_RESIZE_ALL_COLUMNS);
        tableAccount.setFocusable(false);
        tableAccount.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        tableAccount.setShowGrid(true);
        tableAccount.getTableHeader().setResizingAllowed(false);
        tableAccount.getTableHeader().setReorderingAllowed(false);
        tableAccount.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mousePressed(java.awt.event.MouseEvent evt) {
                tableAccountMousePressed(evt);
            }
        });
        jScrollPane1.setViewportView(tableAccount);
        tableAccount.getColumnModel().getSelectionModel().setSelectionMode(javax.swing.ListSelectionModel.SINGLE_INTERVAL_SELECTION);

        jlabel.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel.setForeground(new java.awt.Color(51, 51, 51));
        jlabel.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel.setText("Search by Username:");

        searchAccountfield1.setColumns(20);
        searchAccountfield1.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        jlabel1.setFont(new java.awt.Font("Segoe UI", 1, 24)); // NOI18N
        jlabel1.setForeground(new java.awt.Color(51, 51, 51));
        jlabel1.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        jlabel1.setText("Accounts From The Database");

        btnSearch1.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnSearch1.setText("Search");
        btnSearch1.setFocusable(false);
        btnSearch1.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnSearch1ActionPerformed(evt);
            }
        });

        btnApproveAccount.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnApproveAccount.setText("Approve Selected Account");
        btnApproveAccount.setFocusable(false);
        btnApproveAccount.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnApproveAccountActionPerformed(evt);
            }
        });

        jlabel7.setFont(new java.awt.Font("Segoe UI", 0, 24)); // NOI18N
        jlabel7.setForeground(new java.awt.Color(51, 51, 51));
        jlabel7.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel7.setText("Account Approval");

        jlabel8.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel8.setForeground(new java.awt.Color(51, 51, 51));
        jlabel8.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel8.setText("Grants login access to the system");

        jlabel9.setFont(new java.awt.Font("Segoe UI", 0, 24)); // NOI18N
        jlabel9.setForeground(new java.awt.Color(51, 51, 51));
        jlabel9.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel9.setText("Account Disapproval");

        jlabel10.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel10.setForeground(new java.awt.Color(51, 51, 51));
        jlabel10.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel10.setText("Revokes login access");

        btnRejectAccount.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnRejectAccount.setText("Reject Account");
        btnRejectAccount.setFocusable(false);
        btnRejectAccount.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnRejectAccountActionPerformed(evt);
            }
        });

        jlabel15.setFont(new java.awt.Font("Segoe UI", 0, 24)); // NOI18N
        jlabel15.setForeground(new java.awt.Color(51, 51, 51));
        jlabel15.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel15.setText("Account Removal");

        jlabel16.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel16.setForeground(new java.awt.Color(51, 51, 51));
        jlabel16.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel16.setText("Removes Account From Database");

        btnDeleteAccount.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnDeleteAccount.setText("Delete Account");
        btnDeleteAccount.setFocusable(false);
        btnDeleteAccount.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnDeleteAccountActionPerformed(evt);
            }
        });

        btnClear1.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnClear1.setText("Clear");
        btnClear1.setFocusable(false);
        btnClear1.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnClear1ActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout accountsLayout = new javax.swing.GroupLayout(accounts);
        accounts.setLayout(accountsLayout);
        accountsLayout.setHorizontalGroup(
            accountsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(accountsLayout.createSequentialGroup()
                .addContainerGap()
                .addGroup(accountsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jScrollPane1)
                    .addGroup(accountsLayout.createSequentialGroup()
                        .addComponent(jlabel)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(searchAccountfield1, javax.swing.GroupLayout.PREFERRED_SIZE, 231, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(btnSearch1)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(btnClear1)
                        .addGap(0, 0, Short.MAX_VALUE))
                    .addGroup(accountsLayout.createSequentialGroup()
                        .addGroup(accountsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(jlabel8)
                            .addComponent(btnApproveAccount)
                            .addComponent(jlabel7))
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 192, Short.MAX_VALUE)
                        .addGroup(accountsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(accountsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                .addComponent(jlabel16, javax.swing.GroupLayout.Alignment.TRAILING)
                                .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, accountsLayout.createSequentialGroup()
                                    .addComponent(jlabel15)
                                    .addGap(48, 48, 48)))
                            .addGroup(accountsLayout.createSequentialGroup()
                                .addGap(61, 61, 61)
                                .addComponent(btnDeleteAccount)))
                        .addGap(258, 258, 258)
                        .addGroup(accountsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(accountsLayout.createSequentialGroup()
                                .addGap(53, 53, 53)
                                .addGroup(accountsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                    .addComponent(jlabel10, javax.swing.GroupLayout.Alignment.TRAILING)
                                    .addComponent(btnRejectAccount, javax.swing.GroupLayout.Alignment.TRAILING)))
                            .addComponent(jlabel9))))
                .addContainerGap())
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, accountsLayout.createSequentialGroup()
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(jlabel1)
                .addGap(394, 394, 394))
        );
        accountsLayout.setVerticalGroup(
            accountsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(accountsLayout.createSequentialGroup()
                .addGap(12, 12, 12)
                .addComponent(jlabel1)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(accountsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jlabel)
                    .addComponent(searchAccountfield1, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(btnSearch1)
                    .addComponent(btnClear1))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jScrollPane1, javax.swing.GroupLayout.PREFERRED_SIZE, 400, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(18, 18, 18)
                .addGroup(accountsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(accountsLayout.createSequentialGroup()
                        .addGroup(accountsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(jlabel9)
                            .addComponent(jlabel7))
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addGroup(accountsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(accountsLayout.createSequentialGroup()
                                .addComponent(jlabel8)
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                                .addComponent(btnApproveAccount))
                            .addGroup(accountsLayout.createSequentialGroup()
                                .addComponent(jlabel10)
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                                .addComponent(btnRejectAccount))))
                    .addGroup(accountsLayout.createSequentialGroup()
                        .addGroup(accountsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(jlabel15)
                            .addGroup(accountsLayout.createSequentialGroup()
                                .addGap(38, 38, 38)
                                .addComponent(jlabel16)))
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                        .addComponent(btnDeleteAccount)))
                .addContainerGap(65, Short.MAX_VALUE))
        );

        jTabbedPane1.addTab("Accounts List & Approvals", accounts);

        tableAccount1.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "Full Name", "Email Adress", "Specialization"
            }
        ) {
            Class[] types = new Class [] {
                java.lang.String.class, java.lang.String.class, java.lang.String.class
            };
            boolean[] canEdit = new boolean [] {
                false, false, false
            };

            public Class getColumnClass(int columnIndex) {
                return types [columnIndex];
            }

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        tableAccount1.setAutoResizeMode(javax.swing.JTable.AUTO_RESIZE_ALL_COLUMNS);
        tableAccount1.setFocusable(false);
        tableAccount1.setShowGrid(true);
        tableAccount1.getTableHeader().setResizingAllowed(false);
        tableAccount1.getTableHeader().setReorderingAllowed(false);
        jScrollPane2.setViewportView(tableAccount1);

        jlabel3.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel3.setForeground(new java.awt.Color(51, 51, 51));
        jlabel3.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel3.setText("Search By Doctor Name:");

        searchDoctorField.setColumns(20);
        searchDoctorField.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        btnSearch.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnSearch.setText("Search");
        btnSearch.setFocusable(false);
        btnSearch.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnSearchActionPerformed(evt);
            }
        });

        jlabel4.setFont(new java.awt.Font("Segoe UI", 1, 24)); // NOI18N
        jlabel4.setForeground(new java.awt.Color(51, 51, 51));
        jlabel4.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel4.setText("Registered Doctors");

        btnAssignSpecialization.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnAssignSpecialization.setText("Assign Specialization");
        btnAssignSpecialization.setFocusable(false);
        btnAssignSpecialization.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnAssignSpecializationActionPerformed(evt);
            }
        });

        comboSpecialization.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        comboSpecialization.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Choose Specialization", "Cardiology", "Dermatology", "ENT", "Family Medicine", "Gynecology", "Internal Medicine", "Neurology", "Orthopedics", "Pediatrics", "Psychiatry", "Urology" }));
        comboSpecialization.setFocusable(false);

        jlabel5.setFont(new java.awt.Font("Segoe UI", 0, 24)); // NOI18N
        jlabel5.setForeground(new java.awt.Color(51, 51, 51));
        jlabel5.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel5.setText("Assign Specialization");

        jlabel6.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel6.setForeground(new java.awt.Color(51, 51, 51));
        jlabel6.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel6.setText("Assign a specialization to the selected doctor account");

        btnClear2.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnClear2.setText("Clear");
        btnClear2.setFocusable(false);
        btnClear2.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnClear2ActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout doctorsLayout = new javax.swing.GroupLayout(doctors);
        doctors.setLayout(doctorsLayout);
        doctorsLayout.setHorizontalGroup(
            doctorsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(doctorsLayout.createSequentialGroup()
                .addGap(339, 339, 339)
                .addGroup(doctorsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jlabel6)
                    .addGroup(doctorsLayout.createSequentialGroup()
                        .addGap(98, 98, 98)
                        .addGroup(doctorsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(comboSpecialization, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.PREFERRED_SIZE, 235, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addGroup(doctorsLayout.createSequentialGroup()
                                .addGap(21, 21, 21)
                                .addComponent(btnAssignSpecialization)
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 19, javax.swing.GroupLayout.PREFERRED_SIZE)))))
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
            .addGroup(doctorsLayout.createSequentialGroup()
                .addGroup(doctorsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(doctorsLayout.createSequentialGroup()
                        .addGroup(doctorsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(doctorsLayout.createSequentialGroup()
                                .addGap(443, 443, 443)
                                .addComponent(jlabel4))
                            .addGroup(doctorsLayout.createSequentialGroup()
                                .addGap(436, 436, 436)
                                .addComponent(jlabel5)))
                        .addGap(0, 0, Short.MAX_VALUE))
                    .addGroup(doctorsLayout.createSequentialGroup()
                        .addContainerGap()
                        .addGroup(doctorsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(jScrollPane2, javax.swing.GroupLayout.DEFAULT_SIZE, 1202, Short.MAX_VALUE)
                            .addGroup(doctorsLayout.createSequentialGroup()
                                .addComponent(jlabel3)
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                .addComponent(searchDoctorField, javax.swing.GroupLayout.PREFERRED_SIZE, 200, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                .addComponent(btnSearch)
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                .addComponent(btnClear2)
                                .addGap(0, 0, Short.MAX_VALUE)))))
                .addContainerGap())
        );
        doctorsLayout.setVerticalGroup(
            doctorsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(doctorsLayout.createSequentialGroup()
                .addGap(16, 16, 16)
                .addComponent(jlabel4)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(doctorsLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jlabel3)
                    .addComponent(searchDoctorField, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(btnSearch)
                    .addComponent(btnClear2))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jScrollPane2, javax.swing.GroupLayout.PREFERRED_SIZE, 375, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(18, 18, 18)
                .addComponent(jlabel5)
                .addGap(18, 18, 18)
                .addComponent(jlabel6)
                .addGap(18, 18, 18)
                .addComponent(comboSpecialization, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(btnAssignSpecialization)
                .addContainerGap(25, Short.MAX_VALUE))
        );

        jTabbedPane1.addTab("Doctor Specializations", doctors);

        patientListAdmin.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "Full Name", "Gender & Age", "Date & Time", "Doctor Assigned", "Queue Number", "Status"
            }
        ) {
            Class[] types = new Class [] {
                java.lang.String.class, java.lang.String.class, java.lang.String.class, java.lang.String.class, java.lang.String.class, java.lang.String.class
            };
            boolean[] canEdit = new boolean [] {
                false, false, false, false, false, false
            };

            public Class getColumnClass(int columnIndex) {
                return types [columnIndex];
            }

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        patientListAdmin.setAutoResizeMode(javax.swing.JTable.AUTO_RESIZE_ALL_COLUMNS);
        patientListAdmin.setFocusable(false);
        patientListAdmin.setShowGrid(true);
        patientListAdmin.getTableHeader().setResizingAllowed(false);
        patientListAdmin.getTableHeader().setReorderingAllowed(false);
        jScrollPane3.setViewportView(patientListAdmin);

        jlabel11.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel11.setForeground(new java.awt.Color(51, 51, 51));
        jlabel11.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel11.setText("Search By Full Name");

        fieldSearchPatient.setColumns(20);
        fieldSearchPatient.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        btnSearchFullNamePatient.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnSearchFullNamePatient.setText("Search");
        btnSearchFullNamePatient.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnSearchFullNamePatientActionPerformed(evt);
            }
        });

        jlabel12.setFont(new java.awt.Font("Segoe UI", 1, 24)); // NOI18N
        jlabel12.setForeground(new java.awt.Color(51, 51, 51));
        jlabel12.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel12.setText("Patient Lists");

        btnClearPatientSearchFullName.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnClearPatientSearchFullName.setText("Clear");
        btnClearPatientSearchFullName.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnClearPatientSearchFullNameActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout receptionistLayout = new javax.swing.GroupLayout(receptionist);
        receptionist.setLayout(receptionistLayout);
        receptionistLayout.setHorizontalGroup(
            receptionistLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(receptionistLayout.createSequentialGroup()
                .addContainerGap()
                .addGroup(receptionistLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jScrollPane3, javax.swing.GroupLayout.DEFAULT_SIZE, 1202, Short.MAX_VALUE)
                    .addGroup(receptionistLayout.createSequentialGroup()
                        .addComponent(jlabel11)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(fieldSearchPatient, javax.swing.GroupLayout.PREFERRED_SIZE, 200, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(btnSearchFullNamePatient)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(btnClearPatientSearchFullName)
                        .addGap(0, 0, Short.MAX_VALUE)))
                .addContainerGap())
            .addGroup(receptionistLayout.createSequentialGroup()
                .addGap(481, 481, 481)
                .addComponent(jlabel12)
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        receptionistLayout.setVerticalGroup(
            receptionistLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(receptionistLayout.createSequentialGroup()
                .addGap(33, 33, 33)
                .addComponent(jlabel12)
                .addGap(18, 18, 18)
                .addGroup(receptionistLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jlabel11)
                    .addComponent(fieldSearchPatient, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(btnSearchFullNamePatient)
                    .addComponent(btnClearPatientSearchFullName))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(jScrollPane3, javax.swing.GroupLayout.DEFAULT_SIZE, 551, Short.MAX_VALUE)
                .addContainerGap())
        );

        jTabbedPane1.addTab("Patient's List", receptionist);

        tableActivityLog.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "Full Name", "Action", "Date & Time"
            }
        ) {
            Class[] types = new Class [] {
                java.lang.String.class, java.lang.String.class, java.lang.String.class
            };
            boolean[] canEdit = new boolean [] {
                false, false, false
            };

            public Class getColumnClass(int columnIndex) {
                return types [columnIndex];
            }

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        tableActivityLog.setAutoResizeMode(javax.swing.JTable.AUTO_RESIZE_ALL_COLUMNS);
        tableActivityLog.setShowGrid(true);
        tableActivityLog.getTableHeader().setResizingAllowed(false);
        tableActivityLog.getTableHeader().setReorderingAllowed(false);
        jScrollPane4.setViewportView(tableActivityLog);

        jlabel13.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel13.setForeground(new java.awt.Color(51, 51, 51));
        jlabel13.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel13.setText("Search By Full Name");

        fieldSearchActivityLog.setColumns(20);
        fieldSearchActivityLog.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        btnSearchFullNameActivityLog.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnSearchFullNameActivityLog.setText("Search");
        btnSearchFullNameActivityLog.setFocusable(false);
        btnSearchFullNameActivityLog.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnSearchFullNameActivityLogActionPerformed(evt);
            }
        });

        jlabel14.setFont(new java.awt.Font("Segoe UI", 1, 24)); // NOI18N
        jlabel14.setForeground(new java.awt.Color(51, 51, 51));
        jlabel14.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel14.setText("Receptionist & Doctor Activity Log");

        btnClearFullNameActivityLog.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnClearFullNameActivityLog.setText("Clear");
        btnClearFullNameActivityLog.setFocusable(false);
        btnClearFullNameActivityLog.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnClearFullNameActivityLogActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout patientListLayout = new javax.swing.GroupLayout(patientList);
        patientList.setLayout(patientListLayout);
        patientListLayout.setHorizontalGroup(
            patientListLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(patientListLayout.createSequentialGroup()
                .addContainerGap()
                .addGroup(patientListLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jScrollPane4, javax.swing.GroupLayout.DEFAULT_SIZE, 1202, Short.MAX_VALUE)
                    .addGroup(patientListLayout.createSequentialGroup()
                        .addComponent(jlabel13)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(fieldSearchActivityLog, javax.swing.GroupLayout.PREFERRED_SIZE, 200, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(btnSearchFullNameActivityLog)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(btnClearFullNameActivityLog)
                        .addGap(0, 0, Short.MAX_VALUE)))
                .addContainerGap())
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, patientListLayout.createSequentialGroup()
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(jlabel14)
                .addGap(402, 402, 402))
        );
        patientListLayout.setVerticalGroup(
            patientListLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(patientListLayout.createSequentialGroup()
                .addGap(33, 33, 33)
                .addComponent(jlabel14)
                .addGap(18, 18, 18)
                .addGroup(patientListLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jlabel13)
                    .addComponent(fieldSearchActivityLog, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(btnSearchFullNameActivityLog)
                    .addComponent(btnClearFullNameActivityLog))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jScrollPane4, javax.swing.GroupLayout.DEFAULT_SIZE, 557, Short.MAX_VALUE)
                .addContainerGap())
        );

        jTabbedPane1.addTab("Activity Logs", patientList);

        jlabel19.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel19.setForeground(new java.awt.Color(51, 51, 51));
        jlabel19.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel19.setText("Search By Full Name");

        fieldSearchFullNameFeedback.setColumns(20);
        fieldSearchFullNameFeedback.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        btnSearchFullNameFeedback.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnSearchFullNameFeedback.setText("Search");
        btnSearchFullNameFeedback.setFocusable(false);
        btnSearchFullNameFeedback.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnSearchFullNameFeedbackActionPerformed(evt);
            }
        });

        tableFeedbacks.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "Full Name", "Message & Feedback", "Date & Time"
            }
        ) {
            Class[] types = new Class [] {
                java.lang.String.class, java.lang.String.class, java.lang.String.class
            };
            boolean[] canEdit = new boolean [] {
                false, false, false
            };

            public Class getColumnClass(int columnIndex) {
                return types [columnIndex];
            }

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        tableFeedbacks.setAutoResizeMode(javax.swing.JTable.AUTO_RESIZE_ALL_COLUMNS);
        tableFeedbacks.setShowGrid(true);
        tableFeedbacks.getTableHeader().setResizingAllowed(false);
        tableFeedbacks.getTableHeader().setReorderingAllowed(false);
        jScrollPane8.setViewportView(tableFeedbacks);

        jlabel20.setFont(new java.awt.Font("Segoe UI", 1, 24)); // NOI18N
        jlabel20.setForeground(new java.awt.Color(51, 51, 51));
        jlabel20.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel20.setText("Feedbacks");

        btnClearFullNameSearchFeedback.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnClearFullNameSearchFeedback.setText("Clear");
        btnClearFullNameSearchFeedback.setFocusable(false);
        btnClearFullNameSearchFeedback.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnClearFullNameSearchFeedbackActionPerformed(evt);
            }
        });

        btnViewFullFeedback.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnViewFullFeedback.setText("View Full Message");
        btnViewFullFeedback.setFocusable(false);
        btnViewFullFeedback.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnViewFullFeedbackActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout jPanel1Layout = new javax.swing.GroupLayout(jPanel1);
        jPanel1.setLayout(jPanel1Layout);
        jPanel1Layout.setHorizontalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel1Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jScrollPane8, javax.swing.GroupLayout.DEFAULT_SIZE, 1202, Short.MAX_VALUE)
                    .addGroup(jPanel1Layout.createSequentialGroup()
                        .addComponent(jlabel19)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(fieldSearchFullNameFeedback, javax.swing.GroupLayout.PREFERRED_SIZE, 200, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(btnSearchFullNameFeedback)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(btnClearFullNameSearchFeedback)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(btnViewFullFeedback)))
                .addContainerGap())
            .addGroup(jPanel1Layout.createSequentialGroup()
                .addGap(540, 540, 540)
                .addComponent(jlabel20)
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        jPanel1Layout.setVerticalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel1Layout.createSequentialGroup()
                .addGap(20, 20, 20)
                .addComponent(jlabel20)
                .addGap(31, 31, 31)
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jlabel19)
                    .addComponent(fieldSearchFullNameFeedback, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(btnSearchFullNameFeedback)
                    .addComponent(btnClearFullNameSearchFeedback)
                    .addComponent(btnViewFullFeedback))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jScrollPane8, javax.swing.GroupLayout.DEFAULT_SIZE, 557, Short.MAX_VALUE)
                .addContainerGap())
        );

        jTabbedPane1.addTab("feedbacks", jPanel1);

        jlabel2.setFont(new java.awt.Font("Segoe UI", 1, 24)); // NOI18N
        jlabel2.setForeground(new java.awt.Color(51, 51, 51));
        jlabel2.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel2.setText("Admin DashBoard");

        btnAdminSettings.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnAdminSettings.setText("Settings");
        btnAdminSettings.setFocusable(false);
        btnAdminSettings.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnAdminSettingsActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout adminDashBoardLayout = new javax.swing.GroupLayout(adminDashBoard);
        adminDashBoard.setLayout(adminDashBoardLayout);
        adminDashBoardLayout.setHorizontalGroup(
            adminDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(adminDashBoardLayout.createSequentialGroup()
                .addContainerGap()
                .addGroup(adminDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jTabbedPane1)
                    .addGroup(adminDashBoardLayout.createSequentialGroup()
                        .addComponent(imgButton3)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                        .addGroup(adminDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                            .addComponent(jlabel2, javax.swing.GroupLayout.DEFAULT_SIZE, 350, Short.MAX_VALUE)
                            .addComponent(labelHomePageAdmin, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(btnAdminSettings)))
                .addContainerGap())
        );
        adminDashBoardLayout.setVerticalGroup(
            adminDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(adminDashBoardLayout.createSequentialGroup()
                .addContainerGap()
                .addGroup(adminDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(imgButton3)
                    .addGroup(adminDashBoardLayout.createSequentialGroup()
                        .addGroup(adminDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(adminDashBoardLayout.createSequentialGroup()
                                .addComponent(btnAdminSettings)
                                .addGap(18, 18, 18))
                            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, adminDashBoardLayout.createSequentialGroup()
                                .addComponent(jlabel2)
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)))
                        .addComponent(labelHomePageAdmin)))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jTabbedPane1)
                .addContainerGap())
        );

        mainPanel.add(adminDashBoard, "adminDashBoard");

        receptionistDashBoard.setFocusable(false);

        imgButton4.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        imgButton4.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/mycompany/clinic_system/resources/recep.png"))); // NOI18N
        imgButton4.setBorderPainted(false);
        imgButton4.setContentAreaFilled(false);
        imgButton4.setFocusable(false);

        labelReceptionistHomePage.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        labelReceptionistHomePage.setForeground(new java.awt.Color(51, 51, 51));
        labelReceptionistHomePage.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        labelReceptionistHomePage.setText("Welcome");

        jTabbedPane2.setFocusable(false);
        jTabbedPane2.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        tableDoctorsRecep.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "FullName", "Specialization", "Assigned Patient Count"
            }
        ) {
            Class[] types = new Class [] {
                java.lang.String.class, java.lang.String.class, java.lang.String.class
            };
            boolean[] canEdit = new boolean [] {
                false, false, false
            };

            public Class getColumnClass(int columnIndex) {
                return types [columnIndex];
            }

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        tableDoctorsRecep.setAutoResizeMode(javax.swing.JTable.AUTO_RESIZE_ALL_COLUMNS);
        tableDoctorsRecep.setFocusable(false);
        tableDoctorsRecep.setShowGrid(true);
        tableDoctorsRecep.getTableHeader().setResizingAllowed(false);
        tableDoctorsRecep.getTableHeader().setReorderingAllowed(false);
        jScrollPane5.setViewportView(tableDoctorsRecep);
        tableDoctorsRecep.getColumnModel().getSelectionModel().setSelectionMode(javax.swing.ListSelectionModel.SINGLE_INTERVAL_SELECTION);

        jlabel33.setFont(new java.awt.Font("Segoe UI", 1, 24)); // NOI18N
        jlabel33.setForeground(new java.awt.Color(51, 51, 51));
        jlabel33.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel33.setText("Available Doctors");

        jlabel35.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel35.setForeground(new java.awt.Color(51, 51, 51));
        jlabel35.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jlabel35.setText("Full Name:");

        jlabel36.setFont(new java.awt.Font("Segoe UI", 1, 24)); // NOI18N
        jlabel36.setForeground(new java.awt.Color(51, 51, 51));
        jlabel36.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel36.setText("Add Patient");

        fieldPatientFullname.setColumns(20);
        fieldPatientFullname.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        jlabel37.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel37.setForeground(new java.awt.Color(51, 51, 51));
        jlabel37.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jlabel37.setText("Gender:");

        comboPatientGender.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        comboPatientGender.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Select Gender", "Male", "Female" }));
        comboPatientGender.setFocusable(false);

        jlabel38.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel38.setForeground(new java.awt.Color(51, 51, 51));
        jlabel38.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jlabel38.setText("Age:");

        btnRegisterPatient.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnRegisterPatient.setText("Register Patient");
        btnRegisterPatient.setFocusable(false);
        btnRegisterPatient.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnRegisterPatientActionPerformed(evt);
            }
        });

        jlabel39.setFont(new java.awt.Font("Segoe UI", 1, 24)); // NOI18N
        jlabel39.setForeground(new java.awt.Color(51, 51, 51));
        jlabel39.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel39.setText("Assigned Patient's Doctor");

        jlabel40.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel40.setForeground(new java.awt.Color(51, 51, 51));
        jlabel40.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jlabel40.setText("Patient FullName:");

        comboPatientNoDoctor.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        comboPatientNoDoctor.setFocusable(false);

        comboAvailableDoctors.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        comboAvailableDoctors.setFocusable(false);

        jlabel41.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel41.setForeground(new java.awt.Color(51, 51, 51));
        jlabel41.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jlabel41.setText("Available Doctors:");

        jlabel42.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel42.setForeground(new java.awt.Color(51, 51, 51));
        jlabel42.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel42.setText("Select a patient and assign them to an available doctor.");

        btnAssignPatient.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnAssignPatient.setText("Assign to Doctor");
        btnAssignPatient.setFocusable(false);
        btnAssignPatient.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnAssignPatientActionPerformed(evt);
            }
        });

        jlabel45.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel45.setForeground(new java.awt.Color(51, 51, 51));
        jlabel45.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jlabel45.setText("Intake Notes:");

        fieldIntakeNotes.setColumns(20);
        fieldIntakeNotes.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        imgButton7.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        imgButton7.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/mycompany/clinic_system/resources/patient.png"))); // NOI18N
        imgButton7.setBorderPainted(false);
        imgButton7.setContentAreaFilled(false);
        imgButton7.setFocusable(false);

        fieldPatientAge.setColumns(20);
        fieldPatientAge.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        fieldPatientAge.setText("18");
        fieldPatientAge.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyTyped(java.awt.event.KeyEvent evt) {
                fieldPatientAgeKeyTyped(evt);
            }
        });

        btnPlusAge.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnPlusAge.setText("+");
        btnPlusAge.setFocusable(false);
        btnPlusAge.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnPlusAgeActionPerformed(evt);
            }
        });

        btnMinusAge.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnMinusAge.setText("-");
        btnMinusAge.setFocusable(false);
        btnMinusAge.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnMinusAgeActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout addpatientLayout = new javax.swing.GroupLayout(addpatient);
        addpatient.setLayout(addpatientLayout);
        addpatientLayout.setHorizontalGroup(
            addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(addpatientLayout.createSequentialGroup()
                .addGroup(addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                    .addGroup(javax.swing.GroupLayout.Alignment.LEADING, addpatientLayout.createSequentialGroup()
                        .addContainerGap()
                        .addGroup(addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                                .addGroup(addpatientLayout.createSequentialGroup()
                                    .addComponent(jlabel41, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                                    .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                    .addComponent(comboAvailableDoctors, javax.swing.GroupLayout.PREFERRED_SIZE, 236, javax.swing.GroupLayout.PREFERRED_SIZE))
                                .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, addpatientLayout.createSequentialGroup()
                                    .addComponent(jlabel40, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                                    .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                    .addComponent(comboPatientNoDoctor, javax.swing.GroupLayout.PREFERRED_SIZE, 236, javax.swing.GroupLayout.PREFERRED_SIZE))
                                .addGroup(addpatientLayout.createSequentialGroup()
                                    .addComponent(jlabel42)
                                    .addGap(0, 11, Short.MAX_VALUE)))
                            .addGroup(addpatientLayout.createSequentialGroup()
                                .addGap(76, 76, 76)
                                .addComponent(jlabel39))))
                    .addGroup(addpatientLayout.createSequentialGroup()
                        .addGap(6, 6, 6)
                        .addGroup(addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                            .addGroup(addpatientLayout.createSequentialGroup()
                                .addComponent(jlabel45, javax.swing.GroupLayout.PREFERRED_SIZE, 113, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addGap(18, 18, 18)
                                .addComponent(fieldIntakeNotes))
                            .addGroup(addpatientLayout.createSequentialGroup()
                                .addGroup(addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING, false)
                                    .addComponent(jlabel38, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                                    .addComponent(jlabel37, javax.swing.GroupLayout.Alignment.LEADING, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                                    .addComponent(jlabel35, javax.swing.GroupLayout.Alignment.LEADING, javax.swing.GroupLayout.PREFERRED_SIZE, 113, javax.swing.GroupLayout.PREFERRED_SIZE))
                                .addGap(18, 18, 18)
                                .addGroup(addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                                    .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, addpatientLayout.createSequentialGroup()
                                        .addComponent(jlabel36)
                                        .addGap(18, 18, 18)
                                        .addComponent(imgButton7))
                                    .addComponent(fieldPatientFullname)
                                    .addComponent(comboPatientGender, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                                    .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, addpatientLayout.createSequentialGroup()
                                        .addComponent(fieldPatientAge, javax.swing.GroupLayout.PREFERRED_SIZE, 1, Short.MAX_VALUE)
                                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                        .addComponent(btnPlusAge)
                                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                        .addComponent(btnMinusAge))))))
                    .addGroup(javax.swing.GroupLayout.Alignment.LEADING, addpatientLayout.createSequentialGroup()
                        .addGap(196, 196, 196)
                        .addComponent(btnRegisterPatient, javax.swing.GroupLayout.PREFERRED_SIZE, 200, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addGroup(javax.swing.GroupLayout.Alignment.LEADING, addpatientLayout.createSequentialGroup()
                        .addGap(158, 158, 158)
                        .addComponent(btnAssignPatient)))
                .addGroup(addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(addpatientLayout.createSequentialGroup()
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(jlabel33)
                        .addGap(209, 209, 209))
                    .addGroup(addpatientLayout.createSequentialGroup()
                        .addGap(18, 18, 18)
                        .addComponent(jScrollPane5, javax.swing.GroupLayout.DEFAULT_SIZE, 719, Short.MAX_VALUE)
                        .addContainerGap())))
        );
        addpatientLayout.setVerticalGroup(
            addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(addpatientLayout.createSequentialGroup()
                .addGroup(addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                    .addGroup(javax.swing.GroupLayout.Alignment.LEADING, addpatientLayout.createSequentialGroup()
                        .addGroup(addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(addpatientLayout.createSequentialGroup()
                                .addGap(18, 18, 18)
                                .addComponent(imgButton7)
                                .addGap(18, 18, 18))
                            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, addpatientLayout.createSequentialGroup()
                                .addContainerGap()
                                .addComponent(jlabel36)
                                .addGap(54, 54, 54)))
                        .addGroup(addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jlabel35)
                            .addComponent(fieldPatientFullname, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGap(18, 18, 18)
                        .addGroup(addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(comboPatientGender, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(jlabel37, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                        .addGap(18, 18, 18)
                        .addGroup(addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                                .addComponent(jlabel38)
                                .addComponent(fieldPatientAge, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                            .addGroup(addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                                .addComponent(btnMinusAge)
                                .addComponent(btnPlusAge, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)))
                        .addGap(18, 18, 18)
                        .addGroup(addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jlabel45)
                            .addComponent(fieldIntakeNotes, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGap(18, 18, 18)
                        .addComponent(btnRegisterPatient)
                        .addGap(52, 52, 52)
                        .addComponent(jlabel39)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(jlabel42)
                        .addGap(18, 18, 18)
                        .addGroup(addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jlabel40, javax.swing.GroupLayout.PREFERRED_SIZE, 31, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(comboPatientNoDoctor, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGap(27, 27, 27)
                        .addGroup(addpatientLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jlabel41, javax.swing.GroupLayout.PREFERRED_SIZE, 31, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(comboAvailableDoctors, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGap(30, 30, 30)
                        .addComponent(btnAssignPatient))
                    .addGroup(javax.swing.GroupLayout.Alignment.LEADING, addpatientLayout.createSequentialGroup()
                        .addGap(24, 24, 24)
                        .addComponent(jlabel33)
                        .addGap(27, 27, 27)
                        .addComponent(jScrollPane5, javax.swing.GroupLayout.PREFERRED_SIZE, 573, javax.swing.GroupLayout.PREFERRED_SIZE)))
                .addContainerGap(28, Short.MAX_VALUE))
        );

        jTabbedPane2.addTab("Add & Assign Patient's", addpatient);

        tablePatientListRecep.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "Full Name", "Gender & Age", "Date & Time", "Doctor Assigned", "Queue Number", "Status"
            }
        ) {
            Class[] types = new Class [] {
                java.lang.String.class, java.lang.String.class, java.lang.String.class, java.lang.String.class, java.lang.String.class, java.lang.String.class
            };
            boolean[] canEdit = new boolean [] {
                false, false, false, false, false, false
            };

            public Class getColumnClass(int columnIndex) {
                return types [columnIndex];
            }

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        tablePatientListRecep.setAutoResizeMode(javax.swing.JTable.AUTO_RESIZE_ALL_COLUMNS);
        tablePatientListRecep.setFocusable(false);
        tablePatientListRecep.setShowGrid(true);
        tablePatientListRecep.getTableHeader().setResizingAllowed(false);
        tablePatientListRecep.getTableHeader().setReorderingAllowed(false);
        jScrollPane6.setViewportView(tablePatientListRecep);

        jlabel43.setFont(new java.awt.Font("Segoe UI", 1, 24)); // NOI18N
        jlabel43.setForeground(new java.awt.Color(51, 51, 51));
        jlabel43.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel43.setText("Current Patient's List");

        btnDeletePatientRecep.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnDeletePatientRecep.setText("Remove Selected Patient");
        btnDeletePatientRecep.setFocusable(false);
        btnDeletePatientRecep.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnDeletePatientRecepActionPerformed(evt);
            }
        });

        btnViewMyIntakeNotesFromSelectedPatient.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnViewMyIntakeNotesFromSelectedPatient.setText("View My Intake Notes From Selected Patient");
        btnViewMyIntakeNotesFromSelectedPatient.setFocusable(false);
        btnViewMyIntakeNotesFromSelectedPatient.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnViewMyIntakeNotesFromSelectedPatientActionPerformed(evt);
            }
        });

        jlabel17.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel17.setForeground(new java.awt.Color(51, 51, 51));
        jlabel17.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel17.setText("Search By FullName");

        fieldSearchPatientUserName.setColumns(20);
        fieldSearchPatientUserName.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        btnSearchPatientUserNameAlterTable.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnSearchPatientUserNameAlterTable.setText("Search");
        btnSearchPatientUserNameAlterTable.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnSearchPatientUserNameAlterTableActionPerformed(evt);
            }
        });

        btnClear3.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnClear3.setText("Clear");
        btnClear3.setFocusable(false);
        btnClear3.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnClear3ActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout patientlist1Layout = new javax.swing.GroupLayout(patientlist1);
        patientlist1.setLayout(patientlist1Layout);
        patientlist1Layout.setHorizontalGroup(
            patientlist1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(patientlist1Layout.createSequentialGroup()
                .addGroup(patientlist1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(patientlist1Layout.createSequentialGroup()
                        .addGap(485, 485, 485)
                        .addComponent(jlabel43)
                        .addGap(0, 484, Short.MAX_VALUE))
                    .addGroup(patientlist1Layout.createSequentialGroup()
                        .addContainerGap()
                        .addComponent(btnDeletePatientRecep)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(btnViewMyIntakeNotesFromSelectedPatient)))
                .addContainerGap())
            .addGroup(patientlist1Layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jlabel17)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(fieldSearchPatientUserName, javax.swing.GroupLayout.PREFERRED_SIZE, 200, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(btnSearchPatientUserNameAlterTable)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(btnClear3)
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
            .addGroup(patientlist1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(patientlist1Layout.createSequentialGroup()
                    .addContainerGap()
                    .addComponent(jScrollPane6, javax.swing.GroupLayout.DEFAULT_SIZE, 1202, Short.MAX_VALUE)
                    .addContainerGap()))
        );
        patientlist1Layout.setVerticalGroup(
            patientlist1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(patientlist1Layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jlabel43)
                .addGap(9, 9, 9)
                .addGroup(patientlist1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jlabel17)
                    .addComponent(fieldSearchPatientUserName, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(btnSearchPatientUserNameAlterTable)
                    .addComponent(btnClear3))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 556, Short.MAX_VALUE)
                .addGroup(patientlist1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(btnDeletePatientRecep)
                    .addComponent(btnViewMyIntakeNotesFromSelectedPatient))
                .addGap(17, 17, 17))
            .addGroup(patientlist1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, patientlist1Layout.createSequentialGroup()
                    .addContainerGap(87, Short.MAX_VALUE)
                    .addComponent(jScrollPane6, javax.swing.GroupLayout.PREFERRED_SIZE, 523, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addGap(74, 74, 74)))
        );

        jTabbedPane2.addTab("Patient Queue & Status", patientlist1);

        btnRecepSettings.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnRecepSettings.setText("Settings");
        btnRecepSettings.setFocusable(false);
        btnRecepSettings.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnRecepSettingsActionPerformed(evt);
            }
        });

        jlabel34.setFont(new java.awt.Font("Segoe UI", 1, 24)); // NOI18N
        jlabel34.setForeground(new java.awt.Color(51, 51, 51));
        jlabel34.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel34.setText("Receptionist DashBoard");

        javax.swing.GroupLayout receptionistDashBoardLayout = new javax.swing.GroupLayout(receptionistDashBoard);
        receptionistDashBoard.setLayout(receptionistDashBoardLayout);
        receptionistDashBoardLayout.setHorizontalGroup(
            receptionistDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(receptionistDashBoardLayout.createSequentialGroup()
                .addContainerGap()
                .addGroup(receptionistDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jTabbedPane2)
                    .addGroup(receptionistDashBoardLayout.createSequentialGroup()
                        .addComponent(imgButton4)
                        .addGap(18, 18, 18)
                        .addGroup(receptionistDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(btnRecepSettings, javax.swing.GroupLayout.Alignment.TRAILING)
                            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, receptionistDashBoardLayout.createSequentialGroup()
                                .addComponent(labelReceptionistHomePage, javax.swing.GroupLayout.PREFERRED_SIZE, 350, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addGap(0, 0, Short.MAX_VALUE)))))
                .addContainerGap())
            .addGroup(receptionistDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(receptionistDashBoardLayout.createSequentialGroup()
                    .addGap(134, 134, 134)
                    .addComponent(jlabel34, javax.swing.GroupLayout.DEFAULT_SIZE, 350, Short.MAX_VALUE)
                    .addGap(742, 742, 742)))
        );
        receptionistDashBoardLayout.setVerticalGroup(
            receptionistDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(receptionistDashBoardLayout.createSequentialGroup()
                .addContainerGap()
                .addGroup(receptionistDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(receptionistDashBoardLayout.createSequentialGroup()
                        .addComponent(btnRecepSettings)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(labelReceptionistHomePage)
                        .addGap(23, 23, 23))
                    .addGroup(receptionistDashBoardLayout.createSequentialGroup()
                        .addComponent(imgButton4)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)))
                .addComponent(jTabbedPane2)
                .addContainerGap())
            .addGroup(receptionistDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(receptionistDashBoardLayout.createSequentialGroup()
                    .addGap(28, 28, 28)
                    .addComponent(jlabel34)
                    .addContainerGap(787, Short.MAX_VALUE)))
        );

        mainPanel.add(receptionistDashBoard, "receptionistDashBoard");

        imgButton6.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        imgButton6.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/mycompany/clinic_system/resources/doctor.png"))); // NOI18N
        imgButton6.setBorderPainted(false);
        imgButton6.setContentAreaFilled(false);
        imgButton6.setFocusable(false);

        labelWelcomeDoctor.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        labelWelcomeDoctor.setForeground(new java.awt.Color(51, 51, 51));
        labelWelcomeDoctor.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        labelWelcomeDoctor.setText("Welcome");

        jTabbedPane3.setFocusable(false);
        jTabbedPane3.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        jlabel44.setFont(new java.awt.Font("Segoe UI", 1, 24)); // NOI18N
        jlabel44.setForeground(new java.awt.Color(51, 51, 51));
        jlabel44.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel44.setText("Patient Queue");

        jlabel46.setFont(new java.awt.Font("Segoe UI", 1, 18)); // NOI18N
        jlabel46.setForeground(new java.awt.Color(51, 51, 51));
        jlabel46.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel46.setText("Select a patient from the list above to perform actions below.");

        tableDoctorPatientList.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {
                "Queue Number", "Full Name", "Gender & Age", "Date & Time", "Status"
            }
        ) {
            Class[] types = new Class [] {
                java.lang.String.class, java.lang.String.class, java.lang.String.class, java.lang.String.class, java.lang.String.class
            };
            boolean[] canEdit = new boolean [] {
                false, false, false, false, false
            };

            public Class getColumnClass(int columnIndex) {
                return types [columnIndex];
            }

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        tableDoctorPatientList.setAutoResizeMode(javax.swing.JTable.AUTO_RESIZE_ALL_COLUMNS);
        tableDoctorPatientList.setShowGrid(true);
        tableDoctorPatientList.getTableHeader().setResizingAllowed(false);
        tableDoctorPatientList.getTableHeader().setReorderingAllowed(false);
        jScrollPane7.setViewportView(tableDoctorPatientList);

        btnDeletePatient.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnDeletePatient.setText("Remove");
        btnDeletePatient.setFocusable(false);
        btnDeletePatient.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnDeletePatientActionPerformed(evt);
            }
        });

        jlabel47.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel47.setForeground(new java.awt.Color(51, 51, 51));
        jlabel47.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel47.setText("Remove Patient");

        jlabel48.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel48.setForeground(new java.awt.Color(51, 51, 51));
        jlabel48.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel48.setText("Manage My Notes From Patients");

        btnAddNotes.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnAddNotes.setText("Add Notes");
        btnAddNotes.setFocusable(false);
        btnAddNotes.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnAddNotesActionPerformed(evt);
            }
        });

        btwViewnotes.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btwViewnotes.setText("View Notes");
        btwViewnotes.setFocusable(false);
        btwViewnotes.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btwViewnotesActionPerformed(evt);
            }
        });

        jlabel50.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel50.setForeground(new java.awt.Color(51, 51, 51));
        jlabel50.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel50.setText("Update Status");

        btnChangePatientStatusAsDoctor.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnChangePatientStatusAsDoctor.setText("Change Patient Status");
        btnChangePatientStatusAsDoctor.setFocusable(false);
        btnChangePatientStatusAsDoctor.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnChangePatientStatusAsDoctorActionPerformed(evt);
            }
        });

        comboPatientStatus.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        comboPatientStatus.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Select Status", "Pending / Queued", "Consulting / Serving", "Finished" }));
        comboPatientStatus.setFocusable(false);

        jlabel51.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel51.setForeground(new java.awt.Color(51, 51, 51));
        jlabel51.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel51.setText("Receptionist Intake Notes");

        btnViewReceptionistNotes.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnViewReceptionistNotes.setText("View Notes");
        btnViewReceptionistNotes.setFocusable(false);
        btnViewReceptionistNotes.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnViewReceptionistNotesActionPerformed(evt);
            }
        });

        jlabel18.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jlabel18.setForeground(new java.awt.Color(51, 51, 51));
        jlabel18.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel18.setText("Search By Username");

        fieldPatientFullNameDoctor.setColumns(20);
        fieldPatientFullNameDoctor.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        btnSearch2.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnSearch2.setText("Search");
        btnSearch2.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnSearch2ActionPerformed(evt);
            }
        });

        btnClear.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnClear.setText("Clear");
        btnClear.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnClearActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout addpatient1Layout = new javax.swing.GroupLayout(addpatient1);
        addpatient1.setLayout(addpatient1Layout);
        addpatient1Layout.setHorizontalGroup(
            addpatient1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(addpatient1Layout.createSequentialGroup()
                .addGroup(addpatient1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                    .addGroup(addpatient1Layout.createSequentialGroup()
                        .addContainerGap()
                        .addGroup(addpatient1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(jlabel51)
                            .addComponent(jlabel47))
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addGroup(addpatient1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                            .addComponent(btnViewReceptionistNotes, javax.swing.GroupLayout.DEFAULT_SIZE, 154, Short.MAX_VALUE)
                            .addComponent(btnDeletePatient, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 155, Short.MAX_VALUE)
                        .addGroup(addpatient1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                            .addComponent(btwViewnotes, javax.swing.GroupLayout.PREFERRED_SIZE, 154, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(btnAddNotes, javax.swing.GroupLayout.PREFERRED_SIZE, 154, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGroup(addpatient1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(addpatient1Layout.createSequentialGroup()
                                .addGap(328, 328, 328)
                                .addComponent(btnChangePatientStatusAsDoctor))
                            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, addpatient1Layout.createSequentialGroup()
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                .addComponent(comboPatientStatus, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))))
                    .addGroup(addpatient1Layout.createSequentialGroup()
                        .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(jlabel48)
                        .addGap(313, 313, 313)
                        .addComponent(jlabel50)
                        .addGap(44, 44, 44)))
                .addContainerGap())
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, addpatient1Layout.createSequentialGroup()
                .addGap(0, 0, Short.MAX_VALUE)
                .addComponent(jlabel44)
                .addGap(518, 518, 518))
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, addpatient1Layout.createSequentialGroup()
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(jlabel46)
                .addGap(339, 339, 339))
            .addGroup(addpatient1Layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jlabel18)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(fieldPatientFullNameDoctor, javax.swing.GroupLayout.PREFERRED_SIZE, 230, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(btnSearch2)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(btnClear)
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
            .addGroup(addpatient1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(addpatient1Layout.createSequentialGroup()
                    .addContainerGap()
                    .addComponent(jScrollPane7, javax.swing.GroupLayout.DEFAULT_SIZE, 1202, Short.MAX_VALUE)
                    .addContainerGap()))
        );
        addpatient1Layout.setVerticalGroup(
            addpatient1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, addpatient1Layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jlabel44)
                .addGap(14, 14, 14)
                .addGroup(addpatient1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jlabel18)
                    .addComponent(fieldPatientFullNameDoctor, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(btnSearch2)
                    .addComponent(btnClear))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 401, Short.MAX_VALUE)
                .addComponent(jlabel46)
                .addGap(18, 18, 18)
                .addGroup(addpatient1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jlabel50)
                    .addComponent(jlabel48))
                .addGap(18, 18, 18)
                .addGroup(addpatient1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(btnAddNotes)
                    .addComponent(comboPatientStatus, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(jlabel47)
                    .addComponent(btnDeletePatient))
                .addGap(18, 18, 18)
                .addGroup(addpatient1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(btwViewnotes)
                    .addComponent(btnChangePatientStatusAsDoctor)
                    .addComponent(jlabel51)
                    .addComponent(btnViewReceptionistNotes))
                .addGap(18, 18, 18))
            .addGroup(addpatient1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(addpatient1Layout.createSequentialGroup()
                    .addGap(93, 93, 93)
                    .addComponent(jScrollPane7, javax.swing.GroupLayout.PREFERRED_SIZE, 381, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addContainerGap(197, Short.MAX_VALUE)))
        );

        jTabbedPane3.addTab("Patient Lists", addpatient1);

        btnSettingsDoctor.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnSettingsDoctor.setText("Settings");
        btnSettingsDoctor.setFocusable(false);
        btnSettingsDoctor.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnSettingsDoctorActionPerformed(evt);
            }
        });

        jlabel54.setFont(new java.awt.Font("Segoe UI", 1, 24)); // NOI18N
        jlabel54.setForeground(new java.awt.Color(51, 51, 51));
        jlabel54.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jlabel54.setText("Doctor DashBoard");

        labelDoctorSpecialization.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        labelDoctorSpecialization.setForeground(new java.awt.Color(51, 51, 51));
        labelDoctorSpecialization.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        labelDoctorSpecialization.setText("Specialization:");

        javax.swing.GroupLayout doctorDashBoardLayout = new javax.swing.GroupLayout(doctorDashBoard);
        doctorDashBoard.setLayout(doctorDashBoardLayout);
        doctorDashBoardLayout.setHorizontalGroup(
            doctorDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(doctorDashBoardLayout.createSequentialGroup()
                .addContainerGap()
                .addComponent(imgButton6)
                .addGap(18, 18, 18)
                .addGroup(doctorDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(doctorDashBoardLayout.createSequentialGroup()
                        .addGroup(doctorDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(doctorDashBoardLayout.createSequentialGroup()
                                .addComponent(jlabel54, javax.swing.GroupLayout.PREFERRED_SIZE, 350, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 586, Short.MAX_VALUE))
                            .addGroup(doctorDashBoardLayout.createSequentialGroup()
                                .addComponent(labelDoctorSpecialization, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                                .addGap(556, 556, 556)))
                        .addGap(60, 60, 60)
                        .addComponent(btnSettingsDoctor))
                    .addGroup(doctorDashBoardLayout.createSequentialGroup()
                        .addComponent(labelWelcomeDoctor, javax.swing.GroupLayout.PREFERRED_SIZE, 380, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(0, 0, Short.MAX_VALUE)))
                .addContainerGap())
            .addGroup(doctorDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(doctorDashBoardLayout.createSequentialGroup()
                    .addContainerGap()
                    .addComponent(jTabbedPane3)
                    .addContainerGap()))
        );
        doctorDashBoardLayout.setVerticalGroup(
            doctorDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(doctorDashBoardLayout.createSequentialGroup()
                .addContainerGap()
                .addGroup(doctorDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                    .addGroup(doctorDashBoardLayout.createSequentialGroup()
                        .addGroup(doctorDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jlabel54)
                            .addComponent(btnSettingsDoctor))
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(labelWelcomeDoctor)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(labelDoctorSpecialization))
                    .addComponent(imgButton6))
                .addContainerGap(734, Short.MAX_VALUE))
            .addGroup(doctorDashBoardLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, doctorDashBoardLayout.createSequentialGroup()
                    .addContainerGap(132, Short.MAX_VALUE)
                    .addComponent(jTabbedPane3, javax.swing.GroupLayout.PREFERRED_SIZE, 709, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addContainerGap()))
        );

        mainPanel.add(doctorDashBoard, "doctorDashBoard");

        imgButton5.setFont(new java.awt.Font("Segoe UI", 1, 14)); // NOI18N
        imgButton5.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/mycompany/clinic_system/resources/settings.png"))); // NOI18N
        imgButton5.setBorderPainted(false);
        imgButton5.setContentAreaFilled(false);
        imgButton5.setFocusable(false);

        jLabel1.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jLabel1.setText("UserName:");

        btnBack.setFont(new java.awt.Font("Segoe UI", 0, 24)); // NOI18N
        btnBack.setText("Back");
        btnBack.setFocusable(false);
        btnBack.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnBackActionPerformed(evt);
            }
        });

        btnLogOut.setFont(new java.awt.Font("Segoe UI", 0, 24)); // NOI18N
        btnLogOut.setText("Log out");
        btnLogOut.setFocusable(false);
        btnLogOut.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnLogOutActionPerformed(evt);
            }
        });

        jLabel3.setFont(new java.awt.Font("Segoe UI", 1, 36)); // NOI18N
        jLabel3.setText("Settings Page");

        jLabel5.setFont(new java.awt.Font("Segoe UI", 1, 24)); // NOI18N
        jLabel5.setText("Account Info");

        labelUsernameSettings.setEditable(false);
        labelUsernameSettings.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        jLabel9.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jLabel9.setText("Email Adress:");

        labelEmailSettigns.setEditable(false);
        labelEmailSettigns.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        jLabel10.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jLabel10.setText("Account Role:");

        labelAccountRoleSettings.setEditable(false);
        labelAccountRoleSettings.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        jLabel11.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jLabel11.setText("Current Password:");

        jLabel12.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jLabel12.setText("New Password:");

        jLabel13.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jLabel13.setText("Repeat New Password :");

        jLabel14.setFont(new java.awt.Font("Segoe UI", 1, 24)); // NOI18N
        jLabel14.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        jLabel14.setText("Contact Us");

        jLabel15.setFont(new java.awt.Font("Segoe UI", 1, 24)); // NOI18N
        jLabel15.setText("Change Password");

        btnFeedBack.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnFeedBack.setText("Leave a Message");
        btnFeedBack.setFocusable(false);
        btnFeedBack.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnFeedBackActionPerformed(evt);
            }
        });

        jLabel16.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        jLabel16.setText("Got Some Technical Issue's or Suggestions?");

        btnChangePassword.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        btnChangePassword.setText("Change Password");
        btnChangePassword.setFocusable(false);
        btnChangePassword.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnChangePasswordActionPerformed(evt);
            }
        });

        radioShowPassword.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N
        radioShowPassword.setText("ShowPassword");
        radioShowPassword.setFocusable(false);
        radioShowPassword.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                radioShowPasswordActionPerformed(evt);
            }
        });

        labelOldPass.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        labelNewPass2.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        labelNewPass1.setFont(new java.awt.Font("Segoe UI", 0, 18)); // NOI18N

        javax.swing.GroupLayout settingsPageLayout = new javax.swing.GroupLayout(settingsPage);
        settingsPage.setLayout(settingsPageLayout);
        settingsPageLayout.setHorizontalGroup(
            settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(settingsPageLayout.createSequentialGroup()
                .addGap(44, 44, 44)
                .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                    .addComponent(jLabel1)
                    .addComponent(jLabel9)
                    .addComponent(jLabel10))
                .addGap(18, 18, 18)
                .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING, false)
                        .addComponent(labelEmailSettigns, javax.swing.GroupLayout.Alignment.LEADING)
                        .addComponent(labelUsernameSettings, javax.swing.GroupLayout.Alignment.LEADING)
                        .addComponent(labelAccountRoleSettings, javax.swing.GroupLayout.PREFERRED_SIZE, 320, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addComponent(jLabel5))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, settingsPageLayout.createSequentialGroup()
                        .addComponent(btnLogOut, javax.swing.GroupLayout.PREFERRED_SIZE, 153, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addContainerGap())
                    .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, settingsPageLayout.createSequentialGroup()
                        .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                            .addGroup(settingsPageLayout.createSequentialGroup()
                                .addComponent(btnChangePassword)
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                .addComponent(radioShowPassword))
                            .addGroup(settingsPageLayout.createSequentialGroup()
                                .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                                    .addComponent(jLabel11)
                                    .addComponent(jLabel12)
                                    .addComponent(jLabel13))
                                .addGap(18, 18, 18)
                                .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                    .addComponent(labelOldPass, javax.swing.GroupLayout.PREFERRED_SIZE, 320, javax.swing.GroupLayout.PREFERRED_SIZE)
                                    .addComponent(labelNewPass2, javax.swing.GroupLayout.PREFERRED_SIZE, 320, javax.swing.GroupLayout.PREFERRED_SIZE)
                                    .addComponent(labelNewPass1, javax.swing.GroupLayout.PREFERRED_SIZE, 320, javax.swing.GroupLayout.PREFERRED_SIZE))))
                        .addGap(24, 24, 24))))
            .addGroup(settingsPageLayout.createSequentialGroup()
                .addContainerGap()
                .addComponent(btnBack, javax.swing.GroupLayout.PREFERRED_SIZE, 153, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(imgButton5)
                .addGap(18, 18, 18)
                .addComponent(jLabel3)
                .addGap(427, 427, 427))
            .addGroup(settingsPageLayout.createSequentialGroup()
                .addGap(435, 435, 435)
                .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jLabel16)
                    .addGroup(settingsPageLayout.createSequentialGroup()
                        .addGap(105, 105, 105)
                        .addComponent(btnFeedBack))
                    .addGroup(settingsPageLayout.createSequentialGroup()
                        .addGap(101, 101, 101)
                        .addComponent(jLabel14, javax.swing.GroupLayout.PREFERRED_SIZE, 173, javax.swing.GroupLayout.PREFERRED_SIZE)))
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
            .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, settingsPageLayout.createSequentialGroup()
                    .addContainerGap(938, Short.MAX_VALUE)
                    .addComponent(jLabel15)
                    .addGap(87, 87, 87)))
        );
        settingsPageLayout.setVerticalGroup(
            settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(settingsPageLayout.createSequentialGroup()
                .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(settingsPageLayout.createSequentialGroup()
                        .addGap(15, 15, 15)
                        .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(btnBack)
                            .addComponent(btnLogOut))
                        .addGap(5, 5, 5)
                        .addComponent(jLabel3))
                    .addGroup(settingsPageLayout.createSequentialGroup()
                        .addGap(35, 35, 35)
                        .addComponent(imgButton5)))
                .addGap(224, 224, 224)
                .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                    .addGroup(settingsPageLayout.createSequentialGroup()
                        .addComponent(jLabel5)
                        .addGap(18, 18, 18)
                        .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jLabel1)
                            .addComponent(labelUsernameSettings, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGap(18, 18, 18)
                        .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jLabel9)
                            .addComponent(labelEmailSettigns, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGap(18, 18, 18)
                        .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jLabel10)
                            .addComponent(labelAccountRoleSettings, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)))
                    .addGroup(settingsPageLayout.createSequentialGroup()
                        .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jLabel11)
                            .addComponent(labelOldPass, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGap(18, 18, 18)
                        .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jLabel12)
                            .addComponent(labelNewPass1, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGap(18, 18, 18)
                        .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jLabel13)
                            .addComponent(labelNewPass2, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))))
                .addGap(18, 18, 18)
                .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(btnChangePassword)
                    .addComponent(radioShowPassword))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 120, Short.MAX_VALUE)
                .addComponent(jLabel14)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jLabel16)
                .addGap(18, 18, 18)
                .addComponent(btnFeedBack)
                .addGap(19, 19, 19))
            .addGroup(settingsPageLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(settingsPageLayout.createSequentialGroup()
                    .addGap(367, 367, 367)
                    .addComponent(jLabel15)
                    .addContainerGap(448, Short.MAX_VALUE)))
        );

        mainPanel.add(settingsPage, "settingsPage");

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
        getContentPane().setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(mainPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addContainerGap())
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(mainPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addContainerGap())
        );

        getAccessibleContext().setAccessibleName("Clinic Sync");

        pack();
        setLocationRelativeTo(null);
    }// </editor-fold>//GEN-END:initComponents

    private void btnCreateAccount1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnCreateAccount1ActionPerformed
        CardLayout cl = (CardLayout) mainPanel.getLayout();
        cl.show(mainPanel, "createPage");
    }//GEN-LAST:event_btnCreateAccount1ActionPerformed

    private void fieldUsernameKeyReleased(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_fieldUsernameKeyReleased
        validateCreateAccountInputs();
    }//GEN-LAST:event_fieldUsernameKeyReleased

    private void fieldEmailKeyReleased(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_fieldEmailKeyReleased
        validateCreateAccountInputs();
    }//GEN-LAST:event_fieldEmailKeyReleased

    private void fieldPasswordKeyReleased(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_fieldPasswordKeyReleased
        validateCreateAccountInputs();
    }//GEN-LAST:event_fieldPasswordKeyReleased

    private void backToLoginBtnActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_backToLoginBtnActionPerformed
        CardLayout cl = (CardLayout) mainPanel.getLayout();
        cl.show(mainPanel, "loginPage");
    }//GEN-LAST:event_backToLoginBtnActionPerformed

    private void btnShowPasswordActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnShowPasswordActionPerformed
        if(btnShowPassword.isSelected()) { fieldPassword1.setEchoChar((char)0);} // show
        else { fieldPassword1.setEchoChar('•');} // hide
    }//GEN-LAST:event_btnShowPasswordActionPerformed

    private void btnShowPassword1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnShowPassword1ActionPerformed
        if(btnShowPassword1.isSelected()) { fieldPassword.setEchoChar((char)0);} // show
        else { fieldPassword.setEchoChar('•');} // hide
    }//GEN-LAST:event_btnShowPassword1ActionPerformed

    private void btnVerifyEmailActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnVerifyEmailActionPerformed
        CardLayout cl = (CardLayout) mainPanel.getLayout();
        cl.show(mainPanel, "verifyEmail");
    }//GEN-LAST:event_btnVerifyEmailActionPerformed

    private void btnBackToCreateAccountActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnBackToCreateAccountActionPerformed
        CardLayout cl = (CardLayout) mainPanel.getLayout();
        cl.show(mainPanel, "createPage");
    }//GEN-LAST:event_btnBackToCreateAccountActionPerformed

    private void btnMyCreateAccountActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnMyCreateAccountActionPerformed
        if(!accountCreationValidation) {
            JOptionPane.showMessageDialog(this,"Please Make sure all the inputs are valid");
            return;
        }
            String username = fieldUsername.getText().trim();
            String email = fieldEmail.getText().trim();
            String accountType = String.valueOf(fieldAccountType.getSelectedItem()).trim();
            
            char[] rawPasswordChars = fieldPassword.getPassword();
            String hashPassword = null;
            


            try {
                Hash hash = Password.hash(CharBuffer.wrap(rawPasswordChars)).withBcrypt();
                hashPassword = hash.getResult();

                try(Connection conn = openConnection()) {
                    String sql = "INSERT INTO account (fullname, email, password_hash, role, is_approved, is_verified, otp_code) VALUES (?, ?, ?, ?, ?, ?, ?)";
                    PreparedStatement pstmt = conn.prepareStatement(sql);

                    pstmt.setString(1, username);
                    pstmt.setString(2, email);
                    pstmt.setString(3, hashPassword);
                    pstmt.setString(4, accountType);
                    pstmt.setString(5, "no");
                    pstmt.setString(6, "no");

                    // otp code using javax.mail.jar to email the code
                    SecureRandom random = new SecureRandom();
                    int otp = 100000 + random.nextInt(900000);
                    String otpString = String.valueOf(otp);
                    pstmt.setString(7,otpString);

                    int rowsInserted = pstmt.executeUpdate();
                    if (rowsInserted > 0) {
                        CardLayout cl = (CardLayout) mainPanel.getLayout();
                        cl.show(mainPanel, "verifyEmail");
                        JOptionPane.showMessageDialog(this, "Account created successfully, Please Verify Your Account on the next Window! \n If u stil havent receive the mail the email must be incorrect or doenst match\n please create a new account, and contact admin for the removal of the old account");
                        fieldUsername.setText("");
                        fieldEmail.setText("");
                        fieldPassword.setText("");
                        try {
                            sendOtpEmail(email, otpString);
                        } catch (MessagingException ex) {
                            Logger.getLogger(MainFrame.class.getName()).log(Level.SEVERE, null, ex);
                        }
                    } else {
                        JOptionPane.showMessageDialog(this, "Failed to create account.");
                    }
                }
            } catch (ClassNotFoundException e) {
                JOptionPane.showMessageDialog(this, "MySQL JDBC Driver not found.");
            } catch (SQLException e) {
                JOptionPane.showMessageDialog(this, e.getMessage());
            } finally {
                java.util.Arrays.fill(rawPasswordChars, '\0');
            }
    }//GEN-LAST:event_btnMyCreateAccountActionPerformed

    private void btnResendVerificationCodeActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnResendVerificationCodeActionPerformed
        if(!validateEmailInput()) {
            JOptionPane.showMessageDialog(this, "Please enter a valid email");
            return;
        }
        
        String emailInput = fieldEmail2.getText().trim();
        
        try {
            try(Connection conn = openConnection()) {

                // checking email if exist in the database
                String checkSql = "SELECT email FROM account WHERE email = ?";
                try(PreparedStatement checkStmt = conn.prepareStatement(checkSql)) {
                    checkStmt.setString(1, emailInput);

                    try(java.sql.ResultSet rs = checkStmt.executeQuery()) {
                        if(!rs.next()) {
                            JOptionPane.showMessageDialog(this, "Email not found in account records.");
                            return;
                        }
                    }

                    // generate new OTP
                    SecureRandom random = new SecureRandom();
                    int otp = 100000 + random.nextInt(900000);
                    String newOtp = String.valueOf(otp);

                    // update OTP in database
                    String updateSql = "UPDATE account SET otp_code = ?, is_verified = ? WHERE email = ?";
                    try(PreparedStatement updateStmt = conn.prepareStatement(updateSql)) {
                        updateStmt.setString(1, newOtp);
                        updateStmt.setString(2, "no");
                        updateStmt.setString(3, emailInput);

                        int updateRowsCount = updateStmt.executeUpdate();
                        if(updateRowsCount <= 0) {
                            JOptionPane.showMessageDialog(this, "Failed to update verification code");
                            return;
                        }

                        // send new OTP email
                    }
                    sendOtpEmail(emailInput, newOtp);
                    JOptionPane.showMessageDialog(this, "New vefication code was sent to your email!");
                    
                }
            }
        } catch (ClassNotFoundException e) {
            JOptionPane.showMessageDialog(this, "MySQL JDBC Driver not found.");
        } catch (MessagingException e) {
            JOptionPane.showMessageDialog(this, "OTP updated but email could not be sent. Please try resend again.");
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, e.getMessage());
        }

    }//GEN-LAST:event_btnResendVerificationCodeActionPerformed

    private void btnVefiryEmail1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnVefiryEmail1ActionPerformed
        if (!validateVerifyInputEmail()) {
                JOptionPane.showMessageDialog(this, "Please make sure all inputs are valid.");
                return;
            }

            String emailInput = fieldEmail2.getText().trim();
            String otpInput = fieldPin.getText().trim();

            try {
                try (Connection conn = openConnection()) {

                    // 1) Read current verification state + OTP
                    String selectSql = "SELECT is_verified, otp_code FROM account WHERE email = ?";
                    try (PreparedStatement selectStmt = conn.prepareStatement(selectSql)) {
                        selectStmt.setString(1, emailInput);

                        try (java.sql.ResultSet rs = selectStmt.executeQuery()) {
                            if (!rs.next()) {
                                JOptionPane.showMessageDialog(this, "Email not found.");
                                return;
                            }

                            String isVerifiedFromDb = rs.getString("is_verified");
                            String otpFromDb = rs.getString("otp_code");

                            // 2) Already verified check
                            if ("yes".equalsIgnoreCase(isVerifiedFromDb)) {
                                JOptionPane.showMessageDialog(this, "This account is already verified.");
                                CardLayout cl = (CardLayout) mainPanel.getLayout();
                                cl.show(mainPanel, "loginPage");
                                return;
                            }

                            // 3) Missing/expired OTP check
                            if (otpFromDb == null || otpFromDb.trim().isEmpty()) {
                                JOptionPane.showMessageDialog(this, "Verification code is missing/expired. Please resend OTP.");
                                return;
                            }

                            // 4) Wrong OTP check
                            if (!otpInput.equals(otpFromDb)) {
                                JOptionPane.showMessageDialog(this, "Wrong OTP.");
                                return;
                            }
                        }
                    }

                    // 5) Update to verified (smart WHERE to avoid race issues)
                    String updateSql = "UPDATE account SET is_verified = ?, otp_code = ? " +
                                    "WHERE email = ? AND is_verified = ? AND otp_code = ?";
                    try (PreparedStatement updateStmt = conn.prepareStatement(updateSql)) {
                        updateStmt.setString(1, "yes");
                        updateStmt.setString(2, "");     // clear OTP after success
                        updateStmt.setString(3, emailInput);
                        updateStmt.setString(4, "no");
                        updateStmt.setString(5, otpInput);

                        int updated = updateStmt.executeUpdate();
                        if (updated > 0) {
                            JOptionPane.showMessageDialog(this, "Account verified! Please wait for admin approval.");
                            CardLayout cl = (CardLayout) mainPanel.getLayout();
                            cl.show(mainPanel, "loginPage");
                            fieldEmail2.setText("");
                            fieldPin.setText("");
                        } else {
                            JOptionPane.showMessageDialog(this, "Verification update failed. Please try again.");
                        }
                    }
                }
            } catch (ClassNotFoundException e) {
                JOptionPane.showMessageDialog(this, "MySQL JDBC Driver not found.");
            } catch (SQLException e) {
                JOptionPane.showMessageDialog(this, e.getMessage());
            }

    }//GEN-LAST:event_btnVefiryEmail1ActionPerformed

    private void btnLoginActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnLoginActionPerformed
        if(!loginValidation()) {
            JOptionPane.showMessageDialog(this, "Please Make sure the inputs are valid");
            return;
        }

        String usernameInput = fieldUsername1.getText().trim();  
        char[] loginPasswordChars = fieldPassword1.getPassword();
        
        try {
            try(Connection conn = openConnection()) {
                    String sql = "SELECT fullname, email, password_hash, role, is_approved, is_verified, doctor_specialization FROM account WHERE fullname = ?";
                    PreparedStatement pstmt = conn.prepareStatement(sql);
                    pstmt.setString(1, usernameInput);

                    try(java.sql.ResultSet rs = pstmt.executeQuery()) {
                        if(rs.next()) {
                            String usernameFromDB = rs.getString("fullname");
                            String emailFromDB = rs.getString("email");
                            String passwordHashFromDB = rs.getString("password_hash");
                            String roleFromDB = rs.getString("role");
                            String isApprovedFromDB = rs.getString("is_approved");
                            String isVerifiedFromDB = rs.getString("is_verified");

                            boolean passwordMatches = Password.check(CharBuffer.wrap(loginPasswordChars), passwordHashFromDB).withBcrypt();

                            if(!passwordMatches) {
                                JOptionPane.showMessageDialog(this, "Incorrect Password, Please Try Again");
                                return;
                            }

                            StringBuilder errorMessage = new StringBuilder();
                            if (!"yes".equals(isApprovedFromDB)) {
                                errorMessage.append("- Account is pending admin approval.\n");
                            }
                            if (!"yes".equals(isVerifiedFromDB)) {
                                errorMessage.append("- Account Email is not verified, please verify at create account page.\n");
                            }
                            if (errorMessage.length() > 0) {
                                JOptionPane.showMessageDialog(this, "Please resolve the following:\n" + errorMessage.toString());
                                return;
                            }

                            this.currentFullName = usernameFromDB;
                            this.currentEmail = emailFromDB;
                            this.currentRole = roleFromDB;

                            labelUsernameSettings.setText(currentFullName);
                            labelEmailSettigns.setText(currentEmail);
                            labelAccountRoleSettings.setText(currentRole);

                            JOptionPane.showMessageDialog(this, "Welcome! " +  usernameFromDB);
                            CardLayout cl = (CardLayout) mainPanel.getLayout();

                            
                            fieldUsername1.setText("");
                            fieldPassword1.setText("");
                            
                            switch (currentRole) {
                                case "Admin":
                                    labelHomePageAdmin.setText("Welcome! " + currentFullName);
                                    cl.show(mainPanel, "adminDashBoard");
                                    reloadAdminData();
                                    break;
                                case "Receptionist":
                                    labelReceptionistHomePage.setText("Welcome! " + currentFullName);
                                    cl.show(mainPanel,"receptionistDashBoard");
                                    reloadReceptionistData();
                                    break;
                                case "Doctor":
                                    currentDoctorSpecialization = rs.getString("doctor_specialization");
                                    labelDoctorSpecialization.setText("Specialization: " + currentDoctorSpecialization);
                                    labelWelcomeDoctor.setText("Welcome! " + currentFullName);
                                    cl.show(mainPanel,"doctorDashBoard");
                                    reloadDoctorData();
                                    break;
                                default:
                                    JOptionPane.showMessageDialog(this, "Error Unkown Account Role Please Contact Admin");
                                    break;
                                }

                            if ("Admin".equals(currentRole) || "Receptionist".equals(currentRole) || "Doctor".equals(currentRole)) {
                                startAutoRefresh();
                            }
                        } else {
                            JOptionPane.showMessageDialog(this, "User Not Found");
                        }
                    }

                    
                }
            } catch (ClassNotFoundException e) {
                JOptionPane.showMessageDialog(this, "MySQL JDBC Driver not found.");
            } catch (SQLException e) {
                JOptionPane.showMessageDialog(this, e.getMessage());
            } finally {
                Arrays.fill(loginPasswordChars, '\0');
            }


    }//GEN-LAST:event_btnLoginActionPerformed

    private void btnClear2ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnClear2ActionPerformed
        searchDoctorField.setText("");
        tableAccount1.clearSelection();
        reloadDoctorsAdminData();
        searchDoctorField.requestFocus();
    }//GEN-LAST:event_btnClear2ActionPerformed

    private void btnAssignSpecializationActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnAssignSpecializationActionPerformed
        int selectedRow = tableAccount1.getSelectedRow();

        if (selectedRow == -1) {
            JOptionPane.showMessageDialog(this, "Please select a doctor account from the table first.");
            return;
        }

        String selectedSpecialization = comboSpecialization.getSelectedItem().toString().trim();
        if (selectedSpecialization.equals("Choose Specialization")) {
            JOptionPane.showMessageDialog(this, "Please choose a specific specialization for this doctor.");
            return;
        }

        // tableAccount1 columns: 0=User Name, 1=Email Address, 2=Specialization
        String doctorUsername = String.valueOf(tableAccount1.getValueAt(selectedRow, 0));
        String doctorEmail = String.valueOf(tableAccount1.getValueAt(selectedRow, 1));
        String currentSpecialization = String.valueOf(tableAccount1.getValueAt(selectedRow, 2));

        if (selectedSpecialization.equalsIgnoreCase(currentSpecialization)) {
            JOptionPane.showMessageDialog(this, "This doctor already has the selected specialization.");
            return;
        }

        int confirm = JOptionPane.showConfirmDialog(
            this,
            "Assign specialization?\n\nDoctor: " + doctorUsername +
            "\nEmail: " + doctorEmail +
            "\nNew Specialization: " + selectedSpecialization,
            "Confirm Specialization Update",
            JOptionPane.YES_NO_OPTION
        );

        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }

        try {
            String sql = "UPDATE account SET doctor_specialization = ? WHERE email = ? AND role = ?";

            try (Connection conn = openConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql)) {

                pstmt.setString(1, selectedSpecialization);
                pstmt.setString(2, doctorEmail);
                pstmt.setString(3, "Doctor");

                int updated = pstmt.executeUpdate();

                if (updated > 0) {
                    JOptionPane.showMessageDialog(this, "Doctor specialization assigned successfully.");
                    reloadDoctorsAdminData(); // refresh doctors table
                } else {
                    JOptionPane.showMessageDialog(this, "Update failed. Selected account may not be a doctor.");
                }
            }

        } catch (ClassNotFoundException e) {
            JOptionPane.showMessageDialog(this, "MySQL JDBC Driver not found.");
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, e.getMessage());
        }
    }//GEN-LAST:event_btnAssignSpecializationActionPerformed

    private void btnSearchActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnSearchActionPerformed
        String doctorSearch = searchDoctorField.getText().trim();

        // If search box is empty, reload full doctors list
        if (doctorSearch.isEmpty()) {
            reloadDoctorsAdminData();
            return;
        }

        javax.swing.table.DefaultTableModel model =
        (javax.swing.table.DefaultTableModel) tableAccount1.getModel();
        model.setRowCount(0);

        String sql =
        "SELECT fullname, email, doctor_specialization " +
        "FROM account " +
        "WHERE role = ? AND fullname LIKE ? " +
        "ORDER BY " +
        "CASE " +
        "  WHEN LOWER(fullname) = LOWER(?) THEN 0 " +
        "  WHEN LOWER(fullname) LIKE LOWER(CONCAT(?, '%')) THEN 1 " +
        "  ELSE 2 " +
        "END, fullname ASC";

        try {
            try (Connection conn = openConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql)) {

                String likeValue = "%" + doctorSearch + "%";
                pstmt.setString(1, "Doctor");
                pstmt.setString(2, likeValue);
                pstmt.setString(3, doctorSearch);
                pstmt.setString(4, doctorSearch);

                try (java.sql.ResultSet rs = pstmt.executeQuery()) {
                    while (rs.next()) {
                        String specialization = rs.getString("doctor_specialization");
                        if (specialization == null || specialization.trim().isEmpty()) {
                            specialization = "Not Assigned";
                        }

                        model.addRow(new Object[] {
                            rs.getString("fullname"),
                            rs.getString("email"),
                            specialization
                        });
                    }
                }
            }

        } catch (ClassNotFoundException e) {
            JOptionPane.showMessageDialog(this, "MySQL JDBC Driver not found.");
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, e.getMessage());
        }
    }//GEN-LAST:event_btnSearchActionPerformed

    private void btnClear1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnClear1ActionPerformed
        // Clear any selected row in table
        tableAccount.clearSelection();
        searchAccountfield1.setText("");

        // Reload full account list
        reloadAccountsAdminData();

        // Put cursor back in search box
        searchAccountfield1.requestFocus();
    }//GEN-LAST:event_btnClear1ActionPerformed

    private void btnDeleteAccountActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnDeleteAccountActionPerformed
        int selectedRow = tableAccount.getSelectedRow();

        if (selectedRow == -1) {
            JOptionPane.showMessageDialog(this, "Please select an account first.");
            return;
        }

        // tableAccount columns: 0=Username, 1=Email, 2=Role, 3=Account Approved
        String usernameSelected = String.valueOf(tableAccount.getValueAt(selectedRow, 0));
        String emailSelected = String.valueOf(tableAccount.getValueAt(selectedRow, 1));
        String roleSelected = String.valueOf(tableAccount.getValueAt(selectedRow, 2));

        int confirm = JOptionPane.showConfirmDialog(
            this,
            "Delete this account permanently?\n\nUsername: " + usernameSelected + "\nEmail: " + emailSelected,
            "Confirm Permanent Delete",
            JOptionPane.YES_NO_OPTION,
            JOptionPane.WARNING_MESSAGE
        );

        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }

        try {
            String sql = "DELETE FROM account WHERE email = ? AND role <> ?";

            try (Connection conn = openConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql)) {

                pstmt.setString(1, emailSelected);
                pstmt.setString(2, "Admin");

                int deleted = pstmt.executeUpdate();

                if (deleted > 0) {
                    JOptionPane.showMessageDialog(this, "Account deleted permanently.");
                    reloadAccountsAdminData(); // refresh table
                } else {
                    JOptionPane.showMessageDialog(this, "Delete failed. Account not found or protected.");
                }
            }

        } catch (ClassNotFoundException e) {
            JOptionPane.showMessageDialog(this, "MySQL JDBC Driver not found.");
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, e.getMessage());
        }
    }//GEN-LAST:event_btnDeleteAccountActionPerformed

    private void btnRejectAccountActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnRejectAccountActionPerformed
        int selectedRow = tableAccount.getSelectedRow();

        if (selectedRow == -1) {
            JOptionPane.showMessageDialog(this, "Please select an account first.");
            return;
        }

        // tableAccount columns: 0=Username, 1=Email, 2=Role, 3=Account Approved
        String emailSelected = String.valueOf(tableAccount.getValueAt(selectedRow, 1));
        String roleSelected = String.valueOf(tableAccount.getValueAt(selectedRow, 2));
        String approvedValue = String.valueOf(tableAccount.getValueAt(selectedRow, 3));

        if ("no".equalsIgnoreCase(approvedValue)) {
            JOptionPane.showMessageDialog(this, "This account is already rejected/not approved.");
            return;
        }

        int confirm = JOptionPane.showConfirmDialog(
            this,
            "Reject selected account and revoke access?\n\nEmail: " + emailSelected,
            "Confirm Rejection",
            JOptionPane.YES_NO_OPTION
        );

        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }

        try {
            String sql = "UPDATE account SET is_approved = ? WHERE email = ? AND role <> ?";

            try (Connection conn = openConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql)) {

                pstmt.setString(1, "no");
                pstmt.setString(2, emailSelected);
                pstmt.setString(3, "Admin");

                int updated = pstmt.executeUpdate();

                if (updated > 0) {
                    JOptionPane.showMessageDialog(this, "Account rejected successfully.");
                    reloadAccountsAdminData(); // refresh table
                } else {
                    JOptionPane.showMessageDialog(this, "Reject failed. Account not found or protected.");
                }
            }

        } catch (ClassNotFoundException e) {
            JOptionPane.showMessageDialog(this, "MySQL JDBC Driver not found.");
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, e.getMessage());
        }
    }//GEN-LAST:event_btnRejectAccountActionPerformed

    private void btnApproveAccountActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnApproveAccountActionPerformed
        int selectedRow = tableAccount.getSelectedRow();

        if (selectedRow == -1) {
            JOptionPane.showMessageDialog(this, "Please select an account first.");
            return;
        }

        // tableAccount columns: 0=Username, 1=Email, 2=Role, 3=Account Approved
        String emailSelected = String.valueOf(tableAccount.getValueAt(selectedRow, 1));
        String roleSelected = String.valueOf(tableAccount.getValueAt(selectedRow, 2));
        String approvedValue = String.valueOf(tableAccount.getValueAt(selectedRow, 3));

        if ("yes".equalsIgnoreCase(approvedValue)) {
            JOptionPane.showMessageDialog(this, "This account is already approved.");
            return;
        }

        int confirm = JOptionPane.showConfirmDialog(
            this,
            "Approve selected account?\n\nEmail: " + emailSelected + "\nRole: " + roleSelected,
            "Confirm Approval",
            JOptionPane.YES_NO_OPTION
        );

        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }

        try {
            try (Connection conn = openConnection()) {

                // 1) Read current state for clearer messages
            String checkSql = "SELECT role, is_verified, is_approved, doctor_specialization " +
            "FROM account WHERE email = ? AND role <> ?";
            try (PreparedStatement checkStmt = conn.prepareStatement(checkSql)) {
                checkStmt.setString(1, emailSelected);
                checkStmt.setString(2, "Admin");

                try (java.sql.ResultSet rs = checkStmt.executeQuery()) {
                    if (!rs.next()) {
                        JOptionPane.showMessageDialog(this, "Account not found or protected.");
                        return;
                    }

                    String roleDb = rs.getString("role");
                    String isVerifiedDb = rs.getString("is_verified");
                    String isApprovedDb = rs.getString("is_approved");
                    String specializationDb = rs.getString("doctor_specialization");

                    if (!"yes".equalsIgnoreCase(isVerifiedDb)) {
                        JOptionPane.showMessageDialog(this, "Cannot approve. Account email is not verified yet.");
                        return;
                    }

                    if ("yes".equalsIgnoreCase(isApprovedDb)) {
                        JOptionPane.showMessageDialog(this, "This account is already approved.");
                        return;
                    }

                    // Doctor must have specialization before approval
                    if ("Doctor".equalsIgnoreCase(roleDb) &&
                        (specializationDb == null || specializationDb.trim().isEmpty())) {
                        JOptionPane.showMessageDialog(this,
                            "Cannot approve Doctor account.\nPlease assign doctor specialization first.");
                        return;
                    }
                }
            }

            // 2) Approve
        String updateSql = "UPDATE account SET is_approved = ? " +
        "WHERE email = ? AND role <> ? AND is_verified = ? " +
        "AND (role <> ? OR (doctor_specialization IS NOT NULL AND TRIM(doctor_specialization) <> ''))";

        try (PreparedStatement updateStmt = conn.prepareStatement(updateSql)) {
            updateStmt.setString(1, "yes");
            updateStmt.setString(2, emailSelected);
            updateStmt.setString(3, "Admin");
            updateStmt.setString(4, "yes");
            updateStmt.setString(5, "Doctor");

            int updated = updateStmt.executeUpdate();

            if (updated > 0) {
                JOptionPane.showMessageDialog(this, "Account approved successfully.");
                reloadAccountsAdminData(); // refresh table
            } else {
                JOptionPane.showMessageDialog(this, "Approval failed due to unmet conditions.");
            }
        }
        }

        } catch (ClassNotFoundException e) {
            JOptionPane.showMessageDialog(this, "MySQL JDBC Driver not found.");
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, e.getMessage());
        }
    }//GEN-LAST:event_btnApproveAccountActionPerformed

    private void btnSearch1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnSearch1ActionPerformed
        // re order table once user search for specific name eg mike goes on the first slot
        String userSearch = searchAccountfield1.getText().trim();

        // If search box is empty, reload normal table data
        if (userSearch.isEmpty()) {
            reloadAccountsAdminData();
            return;
        }

        javax.swing.table.DefaultTableModel model = (javax.swing.table.DefaultTableModel) tableAccount.getModel();
        model.setRowCount(0);

        // Exact username match first, then starts-with, then other partial matches
        String sql =
        "SELECT fullname, email, role, is_approved " +
        "FROM account " +
        "WHERE fullname LIKE ? " +
        "ORDER BY " +
        "CASE " +
        "  WHEN LOWER(fullname) = LOWER(?) THEN 0 " +
        "  WHEN LOWER(fullname) LIKE LOWER(CONCAT(?, '%')) THEN 1 " +
        "  ELSE 2 " +
        "END, fullname ASC";

        try {
            try (Connection conn = openConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql)) {

                String likeValue = "%" + userSearch + "%";
                pstmt.setString(1, likeValue);   // WHERE fullname LIKE ?
                pstmt.setString(2, userSearch);  // exact match priority
                pstmt.setString(3, userSearch);  // starts-with priority

                try (java.sql.ResultSet rs = pstmt.executeQuery()) {
                    while (rs.next()) {
                        model.addRow(new Object[]{
                            rs.getString("fullname"),
                            rs.getString("email"),
                            rs.getString("role"),
                            rs.getString("is_approved")
                        });
                    }
                }
            }

            if (model.getRowCount() == 0) {

            }

        } catch (ClassNotFoundException e) {
            JOptionPane.showMessageDialog(this, "MySQL JDBC Driver not found.");
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, e.getMessage());
        }
    }//GEN-LAST:event_btnSearch1ActionPerformed

    private void btnBackActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnBackActionPerformed
        CardLayout cl = (CardLayout) mainPanel.getLayout();
        
        if(currentRole.equals("Admin")) {
            cl.show(mainPanel, "adminDashBoard");
        }
        if(currentRole.equals("Doctor")) {
            cl.show(mainPanel, "doctorDashBoard");
        }
        if(currentRole.equals("Receptionist")) {
            cl.show(mainPanel, "receptionistDashBoard");
        }

    }//GEN-LAST:event_btnBackActionPerformed

    private void btnAdminSettingsActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnAdminSettingsActionPerformed
        CardLayout cl = (CardLayout) mainPanel.getLayout();
        btnFeedBack.setEnabled(false);
        cl.show(mainPanel, "settingsPage");

    }//GEN-LAST:event_btnAdminSettingsActionPerformed

    private void btnLogOutActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnLogOutActionPerformed
        stopAutoRefresh();
        currentFullName = null;
        currentEmail = null;
        currentRole = null;
        CardLayout cl = (CardLayout) mainPanel.getLayout();
        cl.show(mainPanel, "loginPage");
        
    }//GEN-LAST:event_btnLogOutActionPerformed

    private void btnChangePasswordActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnChangePasswordActionPerformed
        // 1) Keep your existing length validation
        if (!passwordChangeValidation()) {
            JOptionPane.showMessageDialog(this, "Passoword Characters must be 8-16 Characters long.");
            return;
        }

        String username = currentFullName;
        String email = currentEmail;
        String role = currentRole;

        // CHANGED: read password fields as char[] only (no getText)
        char[] oldPassChars = labelOldPass.getPassword();
        char[] newPass1Chars = labelNewPass1.getPassword();
        char[] newPass2Chars = labelNewPass2.getPassword();

        try {
            // CHANGED: session check stays, but now inside try so finally still runs
            if (username == null || email == null || role == null) {
                JOptionPane.showMessageDialog(this, "Session expired. Please log in again.");
                CardLayout cl = (CardLayout) mainPanel.getLayout();
                cl.show(mainPanel, "loginPage");
                return;
            }

            // CHANGED: compare char[] directly
            if (!Arrays.equals(newPass1Chars, newPass2Chars)) {
                JOptionPane.showMessageDialog(this, "New password and confirmation do not match.");
                return;
            }

            // CHANGED: compare old/new char[] directly
            if (Arrays.equals(oldPassChars, newPass1Chars)) {
                JOptionPane.showMessageDialog(this, "New password must be different from current password.");
                return;
            }

            try (Connection conn = openConnection()) {

                String selectSql = "SELECT password_hash FROM account WHERE fullname = ? AND email = ? AND role = ?";
                try (PreparedStatement selectStmt = conn.prepareStatement(selectSql)) {
                    selectStmt.setString(1, username);
                    selectStmt.setString(2, email);
                    selectStmt.setString(3, role);

                    try (java.sql.ResultSet rs = selectStmt.executeQuery()) {
                        if (!rs.next()) {
                            JOptionPane.showMessageDialog(this, "Account record not found.");
                            return;
                        }

                        String currentHash = rs.getString("password_hash");

                        // CHANGED: Password4j bcrypt verify
                        if (!Password.check(CharBuffer.wrap(oldPassChars), currentHash).withBcrypt()) {
                            JOptionPane.showMessageDialog(this, "Current password is incorrect.");
                            return;
                        }
                    }
                }

                // CHANGED: Password4j bcrypt hash (replaces BCrypt.hashpw)
                String newHash = Password.hash(CharBuffer.wrap(newPass1Chars)).withBcrypt().getResult();

                String updateSql = "UPDATE account SET password_hash = ? WHERE fullname = ? AND email = ? AND role = ?";
                try (PreparedStatement updateStmt = conn.prepareStatement(updateSql)) {
                    updateStmt.setString(1, newHash);
                    updateStmt.setString(2, username);
                    updateStmt.setString(3, email);
                    updateStmt.setString(4, role);

                    int updated = updateStmt.executeUpdate();
                    if (updated > 0) {
                        JOptionPane.showMessageDialog(this, "Password changed successfully.");
                        labelOldPass.setText("");
                        labelNewPass1.setText("");
                        labelNewPass2.setText("");
                    } else {
                        JOptionPane.showMessageDialog(this, "Password update failed. Please try again.");
                    }
                }
            }

        } catch (ClassNotFoundException | SQLException e) {
            showDatabaseError(e);
        } finally {
            Arrays.fill(oldPassChars, '\0');
            Arrays.fill(newPass1Chars, '\0');
            Arrays.fill(newPass2Chars, '\0');
        }        
    }//GEN-LAST:event_btnChangePasswordActionPerformed

    private void radioShowPasswordActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_radioShowPasswordActionPerformed
        if (radioShowPassword.isSelected()) {
            labelOldPass.setEchoChar((char) 0);
            labelNewPass1.setEchoChar((char) 0);
            labelNewPass2.setEchoChar((char) 0);
        } else {
            labelOldPass.setEchoChar('•');
            labelNewPass1.setEchoChar('•');
            labelNewPass2.setEchoChar('•');
        }
    }//GEN-LAST:event_radioShowPasswordActionPerformed

    private void btnRegisterPatientActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnRegisterPatientActionPerformed

        String patientFullname = fieldPatientFullname.getText();
        String intakeNotes = fieldIntakeNotes.getText();
        String patientGender = comboPatientGender.getSelectedItem().toString().trim();
        String patientAgeText = fieldPatientAge.getText().trim();

        boolean validationPatientFullName = patientFullname.matches("^[A-Za-z][A-Za-z .'\\-]{1,49}$");
        boolean validationIntakeNotes = (intakeNotes.length() >= 3) && (intakeNotes.length() <= 500);

        boolean validationAge = false;
        int patientAgeValue = -1;

        try {
            patientAgeValue = Integer.parseInt(patientAgeText);
            validationAge = patientAgeValue >= 0 && patientAgeValue <= 120;
        } catch (NumberFormatException ex) {
            validationAge = false;
        }


        StringBuilder errorMessage = new StringBuilder();
        if(!validationPatientFullName) {
            errorMessage.append("- Full Name must be 3-50 characters.\n");
        }
        if(comboPatientGender.getSelectedItem().toString().equals("Select Gender")) {
            errorMessage.append("- Please Select A gender.\n");
        }
        if(!validationIntakeNotes) {
            errorMessage.append("- Intake Notes must be between 3 and 500 characters length.\n");
        }
        if (!validationAge) {
            errorMessage.append("- Age must be a number between 0 and 120.\n");
        }


        if(errorMessage.length() > 0) {
            JOptionPane.showMessageDialog(this, "Validation For Patient Error.\n" + errorMessage);
            return;
        }
        
        try {
            try(Connection conn = openConnection()) {
                    String sql = "INSERT INTO patient (fullname, gender_age, date_time, recep_notes, created_by) VALUES (?, ?, ?, ?, ?)";
                    PreparedStatement pstmt = conn.prepareStatement(sql);

                    pstmt.setString(1, patientFullname);
                    pstmt.setString(2, patientGender + ", " + patientAgeValue);

                    LocalDateTime before = LocalDateTime.now();
                    DateTimeFormatter after = DateTimeFormatter.ofPattern("MM-dd-yyyy hh:mm:ss a");
                    String currentDateAndTime = before.format(after);

                    pstmt.setString(3, currentDateAndTime);
                    pstmt.setString(4, intakeNotes);
                    pstmt.setString(5, currentFullName);

                    int rowsInserted = pstmt.executeUpdate();
                    if (rowsInserted > 0) {
                        JOptionPane.showMessageDialog(this, "Patient Sucessfully Added");
                        fieldPatientFullname.setText("");
                        fieldIntakeNotes.setText("");
                        comboPatientGender.setSelectedIndex(0);
                        reloadReceptionistData();
                    } else {
                        JOptionPane.showMessageDialog(this, "Failed to add Patient");
                    }
                    
                    String sqlActivityLog= "INSERT INTO activity_log (fullname, action, date_time) VALUES (?, ?, ?)";
                    PreparedStatement preparedStatementActivityLog = conn.prepareStatement(sqlActivityLog);
                    preparedStatementActivityLog.setString(1, currentFullName);
                    preparedStatementActivityLog.setString(2, currentFullName + " Added Patient: " + patientFullname);
                    preparedStatementActivityLog.setString(3, currentDateAndTime);

                    preparedStatementActivityLog.executeUpdate();
                }
            } catch (ClassNotFoundException | SQLException e) {
                showDatabaseError(e);
            }
    }//GEN-LAST:event_btnRegisterPatientActionPerformed

    private void btnPlusAgeActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnPlusAgeActionPerformed

        String currentValueString = fieldPatientAge.getText().trim();
        int currentValueInt;

        try {
            currentValueInt = Integer.parseInt(currentValueString);
        } catch (NumberFormatException ex) {
            currentValueInt = 0;
        }

        currentValueInt = currentValueInt + 1;
        if (currentValueInt > 120) currentValueInt = 120;

        fieldPatientAge.setText(String.valueOf(currentValueInt));
    }//GEN-LAST:event_btnPlusAgeActionPerformed

    private void btnMinusAgeActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnMinusAgeActionPerformed
        String currentValueString = fieldPatientAge.getText().trim();
        int currentValueInt;

        try {
            currentValueInt = Integer.parseInt(currentValueString);
        } catch (NumberFormatException ex) {
            currentValueInt = 0;
        }

        currentValueInt = currentValueInt - 1;
        if (currentValueInt < 0) currentValueInt = 0;

        fieldPatientAge.setText(String.valueOf(currentValueInt));
    }//GEN-LAST:event_btnMinusAgeActionPerformed

    private void fieldPatientAgeKeyTyped(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_fieldPatientAgeKeyTyped
        char c = evt.getKeyChar();
        if(!Character.isDigit(c) && c != '\b') {
            evt.consume();
        }
    }//GEN-LAST:event_fieldPatientAgeKeyTyped

    private void tableAccountMousePressed(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_tableAccountMousePressed
        int row = tableAccount.rowAtPoint(evt.getPoint());

        if(row < 0) {
            tableAccount.clearSelection();
        }
    }//GEN-LAST:event_tableAccountMousePressed

    private void btnAssignPatientActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnAssignPatientActionPerformed

        String selectedDoctor = comboAvailableDoctors.getSelectedItem().toString().trim();
        String patientString = comboPatientNoDoctor.getSelectedItem().toString().trim();

        int patientIndex = comboPatientNoDoctor.getSelectedIndex();

        if (patientIndex <= 0) {
        JOptionPane.showMessageDialog(this, "Please select a patient first.");
        return;
        }
        if (selectedDoctor.isEmpty() || selectedDoctor.equals("Select Doctor")) {
            JOptionPane.showMessageDialog(this, "Please select a doctor first.");
            return;
        }
        if (patientIndex >= unassignedPatientIds.size()) {
            JOptionPane.showMessageDialog(this, "Invalid patient selection. Please reload and try again.");
            return;
        }

        int patientId = unassignedPatientIds.get(patientIndex);
        if (patientId <= 0) {
            JOptionPane.showMessageDialog(this, "Invalid patient ID. Please reload and try again.");
            return;
        }

        int result = JOptionPane.showConfirmDialog(this, "Assigning Patient: " + patientString + "\n Doctor: " + selectedDoctor  ,"Confirmation Of Assigning Patient",JOptionPane.YES_NO_OPTION);

        if(result == JOptionPane.NO_OPTION) {
            reloadReceptionistData();
            return;
        }

        // queue rules : get highest number and + 1 for that doctor
        String nextQueueSql =
        "SELECT COALESCE(MAX(queue_number), 0) + 1 AS next_queue " +
        "FROM patient " +
        "WHERE doctor_assigned = ?";

        // assign doctor + queue number + default status of patient
        String updateSql =
        "UPDATE patient " +
        "SET doctor_assigned = ?, queue_number = ?, status = ? " +
        "WHERE patient_id = ? " +
        "  AND (doctor_assigned IS NULL OR TRIM(doctor_assigned) = '')";

    try {
    try (Connection conn = openConnection()) {
        conn.setAutoCommit(false);

        try {
            int nextQueue = 1;

            // Compute next queue number
            try (PreparedStatement queueStmt = conn.prepareStatement(nextQueueSql)) {
                queueStmt.setString(1, selectedDoctor);

                try (java.sql.ResultSet rs = queueStmt.executeQuery()) {
                    if (rs.next()) {
                        nextQueue = rs.getInt("next_queue");
                        if (nextQueue <= 0) {
                            nextQueue = 1;
                        }
                    }
                }
            }

            // Perform assignment
            try (PreparedStatement updateStmt = conn.prepareStatement(updateSql)) {
                updateStmt.setString(1, selectedDoctor);
                updateStmt.setInt(2, nextQueue);
                updateStmt.setString(3, "Pending / Queued");
                updateStmt.setInt(4, patientId);

                int updated = updateStmt.executeUpdate();
                if (updated <= 0) {
                    conn.rollback();
                    JOptionPane.showMessageDialog(this, "Assignment failed. Patient may already be assigned. Please reload.");
                    return;
                }
            }

            conn.commit();
            JOptionPane.showMessageDialog(this, "Assigned successfully. Queue Number: " + nextQueue);

            // Reload so assigned patient disappears from unassigned combo
            reloadReceptionistData();

            comboPatientNoDoctor.setSelectedIndex(0);
            comboAvailableDoctors.setSelectedIndex(0);

            LocalDateTime before = LocalDateTime.now();
            DateTimeFormatter after = DateTimeFormatter.ofPattern("MM-dd-yyyy hh:mm:ss a");
            String currentDateAndTime = before.format(after);
                    
            String sqlActivityLog= "INSERT INTO activity_log (fullname, action, date_time) VALUES (?, ?, ?)";
            PreparedStatement preparedStatementActivityLog = conn.prepareStatement(sqlActivityLog);
            preparedStatementActivityLog.setString(1, currentFullName);
            preparedStatementActivityLog.setString(2, currentFullName + " Assigned Patient: " + patientString + " To Doctor: " + selectedDoctor);
            preparedStatementActivityLog.setString(3, currentDateAndTime);
            preparedStatementActivityLog.executeUpdate();

        } catch (SQLException ex) {
            conn.rollback();
            throw ex;
        } finally {
            conn.setAutoCommit(true);
        }
    }
    
    } catch (ClassNotFoundException | SQLException e) {
        showDatabaseError(e);
    }
    }//GEN-LAST:event_btnAssignPatientActionPerformed

    private void btnViewMyIntakeNotesFromSelectedPatientActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnViewMyIntakeNotesFromSelectedPatientActionPerformed
        int selectedRow = tablePatientListRecep.getSelectedRow();

        if(selectedRow < 0) {
            JOptionPane.showMessageDialog(this , "Please select a patient row first");
            return;
        }

        String selectedFullName =  String.valueOf(tablePatientListRecep.getValueAt(selectedRow, 0));
        String selectedDateTime =  String.valueOf(tablePatientListRecep.getValueAt(selectedRow, 2));

        // Fetch all non-admin accounts
        String sql = "SELECT recep_notes " +
        "FROM patient " +
        "WHERE fullname = ? AND created_by = ? " +
        "LIMIT 1";

        try {
            try (Connection conn = openConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql)) {

                pstmt.setString(1, selectedFullName);
                pstmt.setString(2, currentFullName);

                try (java.sql.ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        String notes = rs.getString("recep_notes");

                        if (notes == null || notes.trim().isEmpty()) {
                            JOptionPane.showMessageDialog(this, "No intake notes found for this patient.");
                        } else {
                            JOptionPane.showMessageDialog(this, notes, "My Intake Notes", JOptionPane.INFORMATION_MESSAGE);
                        }
                    } else {
                        JOptionPane.showMessageDialog(this, "You can only view intake notes from patients you created.");
                    }
                }

            }

        } catch (ClassNotFoundException | SQLException e) {
            showDatabaseError(e);
        }
    }//GEN-LAST:event_btnViewMyIntakeNotesFromSelectedPatientActionPerformed

    private void btnRecepSettingsActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnRecepSettingsActionPerformed
        CardLayout cl = (CardLayout) mainPanel.getLayout();
        cl.show(mainPanel, "settingsPage");
    }//GEN-LAST:event_btnRecepSettingsActionPerformed

    private void btnDeletePatientRecepActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnDeletePatientRecepActionPerformed
        int selectedViewRow = tablePatientListRecep.getSelectedRow();

        if(selectedViewRow < 0) {
            JOptionPane.showMessageDialog(this , "Please select a patient row first");
            return;
        }

        int selectedModelRow = tablePatientListRecep.convertRowIndexToModel(selectedViewRow);
        if (selectedModelRow < 0 || selectedModelRow >= recepTablePatientIds.size()) {
            JOptionPane.showMessageDialog(this, "Invalid patient selection. Please reload and try again.");
            return;
        }

        int selectedPatientId = recepTablePatientIds.get(selectedModelRow);
        String selectedFullName = String.valueOf(tablePatientListRecep.getModel().getValueAt(selectedModelRow, 0));
        
        int result = JOptionPane.showConfirmDialog(this, "Removing Patient: " + selectedFullName + " (ID: " + selectedPatientId + ")" ,"Confirmation Of Deletion",JOptionPane.YES_NO_OPTION);

        if(result == JOptionPane.NO_OPTION) {
            reloadReceptionistData();
            return;
        }

        String sql = "DELETE FROM patient WHERE patient_id = ?";

        try {
            try (Connection conn = openConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql)) {

                pstmt.setInt(1, selectedPatientId);

                int row = pstmt.executeUpdate();

                if(row > 0) {
                    JOptionPane.showMessageDialog(null, "Patient deleted successfully!");
                    reloadReceptionistData();
                }

                LocalDateTime before = LocalDateTime.now();
                DateTimeFormatter after = DateTimeFormatter.ofPattern("MM-dd-yyyy hh:mm:ss a");
                String currentDateAndTime = before.format(after);
                        
                String sqlActivityLog= "INSERT INTO activity_log (fullname, action, date_time) VALUES (?, ?, ?)";
                PreparedStatement preparedStatementActivityLog = conn.prepareStatement(sqlActivityLog);
                preparedStatementActivityLog.setString(1, currentFullName);
                preparedStatementActivityLog.setString(2, currentFullName + " Deleted Patient ID: " + selectedPatientId + " Name: " + selectedFullName);
                preparedStatementActivityLog.setString(3, currentDateAndTime);
                
                preparedStatementActivityLog.executeUpdate();
                
            }   catch (SQLException e) {
                e.printStackTrace();
            }
        } catch (ClassNotFoundException e) {
            showDatabaseError(e);
        }
    }//GEN-LAST:event_btnDeletePatientRecepActionPerformed

    private void btnSearchPatientUserNameAlterTableActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnSearchPatientUserNameAlterTableActionPerformed
        String userSearch = fieldSearchPatientUserName.getText().trim();

        javax.swing.table.DefaultTableModel model =
            (javax.swing.table.DefaultTableModel) tablePatientListRecep.getModel();

        // Initialize sorter once (or re-init if model changed)
        if (recepPatientSorter == null || recepPatientSorter.getModel() != model) {
            recepPatientSorter = new javax.swing.table.TableRowSorter<>(model);
            tablePatientListRecep.setRowSorter(recepPatientSorter);
        }

        // No popup: empty search = show all rows
        if (userSearch.isEmpty()) {
            recepPatientSorter.setRowFilter(null);
            return;
        }

        // Search by patient fullname column (column index 0), case-insensitive
        // Pattern.quote prevents regex issues from user input
        recepPatientSorter.setRowFilter(
            javax.swing.RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(userSearch), 0)
        );
    }//GEN-LAST:event_btnSearchPatientUserNameAlterTableActionPerformed

    private void btnClear3ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnClear3ActionPerformed
        fieldSearchPatientUserName.setText("");

        if (recepPatientSorter != null) {
            recepPatientSorter.setRowFilter(null); // show all rows again
        }

        tablePatientListRecep.clearSelection();
        fieldSearchPatientUserName.requestFocus();
    }//GEN-LAST:event_btnClear3ActionPerformed

    private void btnFeedBackActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnFeedBackActionPerformed

        String messageInput = JOptionPane.showInputDialog(this, "Enter Your Feedback:");
        if (messageInput == null) {
            return;
        }
        String message = messageInput.trim();

        if(message.length() <= 50) {
            JOptionPane.showMessageDialog(this, "Feedback Message Must be atleast 50 characters");
            return;
        }

        try {
            try(Connection conn = openConnection()) {
                    String sql = "INSERT INTO feedback (fullname, email, message, date_time) VALUES (?, ?, ?, ?)";
                    PreparedStatement pstmt = conn.prepareStatement(sql);

                    LocalDateTime before = LocalDateTime.now();
                    DateTimeFormatter after = DateTimeFormatter.ofPattern("MM-dd-yyyy hh:mm:ss a");
                    String currentDateAndTime = before.format(after);

                    pstmt.setString(1, currentFullName);
                    pstmt.setString(2, currentEmail);
                    pstmt.setString(3, message);
                    pstmt.setString(4, currentDateAndTime);

                    int rowsInserted = pstmt.executeUpdate();
                    if (rowsInserted > 0) {
                        JOptionPane.showMessageDialog(this, "Thank You For Your Feedback!");
                        reloadReceptionistData();
                    } else {
                        JOptionPane.showMessageDialog(this, "Failed to Submit Feedback");
                    }
                }
            } catch (ClassNotFoundException | SQLException e) {
                showDatabaseError(e);
            }
            
    
    }//GEN-LAST:event_btnFeedBackActionPerformed

    private void btnSettingsDoctorActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnSettingsDoctorActionPerformed

    CardLayout cl = (CardLayout) mainPanel.getLayout();
    cl.show(mainPanel, "settingsPage");

    }//GEN-LAST:event_btnSettingsDoctorActionPerformed

    private void btnChangePatientStatusAsDoctorActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnChangePatientStatusAsDoctorActionPerformed
        String selectedPatientStatus = comboPatientStatus.getSelectedItem().toString().trim();

        if(selectedPatientStatus.equals("Select Status")) {
            JOptionPane.showMessageDialog(this, "Please Select a status");
            return;
        }

        int selectedViewRow = tableDoctorPatientList.getSelectedRow();
        if(selectedViewRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a patient row first");
            return;
        }

        int selectedModelRow = tableDoctorPatientList.convertRowIndexToModel(selectedViewRow);
        if (selectedModelRow < 0 || selectedModelRow >= doctorTablePatientIds.size()) {
            JOptionPane.showMessageDialog(this, "Invalid patient selection. Please reload and try again.");
            return;
        }

        int selectedPatientId = doctorTablePatientIds.get(selectedModelRow);
        String selectedPatientName = String.valueOf(tableDoctorPatientList.getModel().getValueAt(selectedModelRow, 1));

        int result = JOptionPane.showConfirmDialog(this, "Update Patient: " + selectedPatientName + "\nStatus: " + selectedPatientStatus, "Confirm Status Update", JOptionPane.YES_NO_OPTION);
        if (result == JOptionPane.NO_OPTION) {
            return;
        }
        
        try(Connection conn = openConnection()) {
                String sql = "UPDATE patient SET status = ? WHERE patient_id = ?";
                PreparedStatement pstmt = conn.prepareStatement(sql);

                pstmt.setString(1, selectedPatientStatus);
                pstmt.setInt(2, selectedPatientId);

                int rowsUpdated = pstmt.executeUpdate();
                
                if (rowsUpdated > 0) {
                    JOptionPane.showMessageDialog(this, "Patient status updated successfully!");
                    reloadDoctorData();
                }

                LocalDateTime before = LocalDateTime.now();
                DateTimeFormatter after = DateTimeFormatter.ofPattern("MM-dd-yyyy hh:mm:ss a");
                String currentDateAndTime = before.format(after);
        
                String sqlActivityLog= "INSERT INTO activity_log (fullname, action, date_time) VALUES (?, ?, ?)";
                PreparedStatement preparedStatementActivityLog = conn.prepareStatement(sqlActivityLog);
                preparedStatementActivityLog.setString(1, currentFullName);
                preparedStatementActivityLog.setString(2, currentFullName + " Changed Patient Status of "  + selectedPatientName + " to " + selectedPatientStatus);
                preparedStatementActivityLog.setString(3, currentDateAndTime);

                preparedStatementActivityLog.executeUpdate();                
        } catch (ClassNotFoundException | SQLException e) {
            showDatabaseError(e);
        }
    }//GEN-LAST:event_btnChangePatientStatusAsDoctorActionPerformed

    private void btnDeletePatientActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnDeletePatientActionPerformed

        int selectedViewRow = tableDoctorPatientList.getSelectedRow();
        if(selectedViewRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a patient row first");
            return;
        }

        int selectedModelRow = tableDoctorPatientList.convertRowIndexToModel(selectedViewRow);
        if (selectedModelRow < 0 || selectedModelRow >= doctorTablePatientIds.size()) {
            JOptionPane.showMessageDialog(this, "Invalid patient selection. Please reload and try again.");
            return;
        }

        int selectedPatientId = doctorTablePatientIds.get(selectedModelRow);
        String selectedPatientName = String.valueOf(tableDoctorPatientList.getModel().getValueAt(selectedModelRow, 1));

        int result = JOptionPane.showConfirmDialog(this, "Delete Patient: " + selectedPatientName, "Confirm Status Update", JOptionPane.YES_NO_OPTION);
        if (result == JOptionPane.NO_OPTION) {
            return;
        }
        
        try(Connection conn = openConnection()) {
                String sql = "DELETE FROM patient WHERE patient_id = ?";
                PreparedStatement pstmt = conn.prepareStatement(sql);

                pstmt.setInt(1, selectedPatientId);

                int rowsUpdated = pstmt.executeUpdate();
                
                if (rowsUpdated > 0) {
                    JOptionPane.showMessageDialog(this, "Patient deleted successfully!");
                    reloadDoctorData();
                }

                LocalDateTime before = LocalDateTime.now();
                DateTimeFormatter after = DateTimeFormatter.ofPattern("MM-dd-yyyy hh:mm:ss a");
                String currentDateAndTime = before.format(after);
        
                String sqlActivityLog= "INSERT INTO activity_log (fullname, action, date_time) VALUES (?, ?, ?)";
                PreparedStatement preparedStatementActivityLog = conn.prepareStatement(sqlActivityLog);
                preparedStatementActivityLog.setString(1, currentFullName);
                preparedStatementActivityLog.setString(2, currentFullName + " Deleted Patient: "  + selectedPatientName);
                preparedStatementActivityLog.setString(3, currentDateAndTime);

                preparedStatementActivityLog.executeUpdate();                
        } catch (ClassNotFoundException | SQLException e) {
            showDatabaseError(e);
        }
    }//GEN-LAST:event_btnDeletePatientActionPerformed

    private void btnViewReceptionistNotesActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnViewReceptionistNotesActionPerformed
    int selectedViewRow = tableDoctorPatientList.getSelectedRow();
        if(selectedViewRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a patient row first");
            return;
        }

        int selectedModelRow = tableDoctorPatientList.convertRowIndexToModel(selectedViewRow);
        if (selectedModelRow < 0 || selectedModelRow >= doctorTablePatientIds.size()) {
            JOptionPane.showMessageDialog(this, "Invalid patient selection. Please reload and try again.");
            return;
        }

        int selectedPatientId = doctorTablePatientIds.get(selectedModelRow);
        String selectedPatientName = String.valueOf(tableDoctorPatientList.getModel().getValueAt(selectedModelRow, 1));

        
        try(Connection conn = openConnection()) {
            String sql = "SELECT recep_notes FROM patient WHERE patient_id = ?";
            PreparedStatement pstmt = conn.prepareStatement(sql);
            pstmt.setInt(1, selectedPatientId);
                
        try (ResultSet rs = pstmt.executeQuery()) {
            if (rs.next()) {
                String recepNotes = rs.getString("recep_notes");
                JOptionPane.showMessageDialog(this, recepNotes, "Receptionist Intake Notes", JOptionPane.INFORMATION_MESSAGE);
            } else {
                JOptionPane.showMessageDialog(this, "No receptionist notes found for this patient.", "No Notes", JOptionPane.INFORMATION_MESSAGE);
            }
        }
                
    } catch (ClassNotFoundException | SQLException e) {
        showDatabaseError(e);
    }
                
    }//GEN-LAST:event_btnViewReceptionistNotesActionPerformed

    private void btnAddNotesActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnAddNotesActionPerformed
        int selectedViewRow = tableDoctorPatientList.getSelectedRow();
        if(selectedViewRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a patient row first");
            return;
        }

        int selectedModelRow = tableDoctorPatientList.convertRowIndexToModel(selectedViewRow);
        if (selectedModelRow < 0 || selectedModelRow >= doctorTablePatientIds.size()) {
            JOptionPane.showMessageDialog(this, "Invalid patient selection. Please reload and try again.");
            return;
        }

        int selectedPatientId = doctorTablePatientIds.get(selectedModelRow);
        String selectedPatientName = String.valueOf(tableDoctorPatientList.getModel().getValueAt(selectedModelRow, 1));

        String doctorNotesInput = JOptionPane.showInputDialog(this,
                "Enter doctor notes for: " + selectedPatientName + "\n(Leave empty to remove notes)",
                "Add / Update Doctor Notes",
                JOptionPane.PLAIN_MESSAGE);

        if (doctorNotesInput == null) {
            return;
        }

        String doctorNotes = doctorNotesInput.trim();

        try(Connection conn = openConnection()) {
            String sql = "UPDATE patient SET doctor_notes = ? WHERE patient_id = ?";
            PreparedStatement pstmt = conn.prepareStatement(sql);

            if (doctorNotes.isEmpty()) {
                pstmt.setNull(1, java.sql.Types.VARCHAR);
            } else {
                pstmt.setString(1, doctorNotes);
            }
            pstmt.setInt(2, selectedPatientId);

            int rowsUpdated = pstmt.executeUpdate();

            if (rowsUpdated > 0) {
                JOptionPane.showMessageDialog(this, "Doctor notes saved successfully!");

                LocalDateTime before = LocalDateTime.now();
                DateTimeFormatter after = DateTimeFormatter.ofPattern("MM-dd-yyyy hh:mm:ss a");
                String currentDateAndTime = before.format(after);

                String sqlActivityLog= "INSERT INTO activity_log (fullname, action, date_time) VALUES (?, ?, ?)";
                PreparedStatement preparedStatementActivityLog = conn.prepareStatement(sqlActivityLog);
                preparedStatementActivityLog.setString(1, currentFullName);
                preparedStatementActivityLog.setString(2, currentFullName + " Updated Doctor Notes of " + selectedPatientName + (doctorNotes.isEmpty() ? " (cleared notes)" : ""));
                preparedStatementActivityLog.setString(3, currentDateAndTime);

                preparedStatementActivityLog.executeUpdate();
            } else {
                JOptionPane.showMessageDialog(this, "Failed to save doctor notes.");
            }
        } catch (ClassNotFoundException | SQLException e) {
            showDatabaseError(e);
        }
    }//GEN-LAST:event_btnAddNotesActionPerformed

    private void btwViewnotesActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btwViewnotesActionPerformed
        int selectedViewRow = tableDoctorPatientList.getSelectedRow();
        if(selectedViewRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a patient row first");
            return;
        }

        int selectedModelRow = tableDoctorPatientList.convertRowIndexToModel(selectedViewRow);
        if (selectedModelRow < 0 || selectedModelRow >= doctorTablePatientIds.size()) {
            JOptionPane.showMessageDialog(this, "Invalid patient selection. Please reload and try again.");
            return;
        }

        int selectedPatientId = doctorTablePatientIds.get(selectedModelRow);

        try(Connection conn = openConnection()) {
            String sql = "SELECT doctor_notes FROM patient WHERE patient_id = ?";
            PreparedStatement pstmt = conn.prepareStatement(sql);
            pstmt.setInt(1, selectedPatientId);

            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    String doctorNotes = rs.getString("doctor_notes");
                    if (doctorNotes == null || doctorNotes.trim().isEmpty()) {
                        JOptionPane.showMessageDialog(this, "No doctor notes yet for this patient.", "Doctor Notes", JOptionPane.INFORMATION_MESSAGE);
                    } else {
                        JOptionPane.showMessageDialog(this, doctorNotes, "Doctor Notes", JOptionPane.INFORMATION_MESSAGE);
                    }
                } else {
                    JOptionPane.showMessageDialog(this, "Patient not found.", "Doctor Notes", JOptionPane.WARNING_MESSAGE);
                }
            }
        } catch (ClassNotFoundException | SQLException e) {
            showDatabaseError(e);
        }
    }//GEN-LAST:event_btwViewnotesActionPerformed

    private void btnSearch2ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnSearch2ActionPerformed
        String userSearch = fieldPatientFullNameDoctor.getText().trim();

        javax.swing.table.DefaultTableModel model =
            (javax.swing.table.DefaultTableModel) tableDoctorPatientList.getModel();

        // Initialize sorter once (or re-init if model changed)
        if (doctorPatientSorter == null || doctorPatientSorter.getModel() != model) {
            doctorPatientSorter = new javax.swing.table.TableRowSorter<>(model);
            tableDoctorPatientList.setRowSorter(doctorPatientSorter);
        }

        // No popup: empty search = show all rows
        if (userSearch.isEmpty()) {
            doctorPatientSorter.setRowFilter(null);
            return;
        }

        // Search by patient fullname column (column index 1), case-insensitive
        // Pattern.quote prevents regex issues from user input
        doctorPatientSorter.setRowFilter(
            javax.swing.RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(userSearch), 1)
        );
    }//GEN-LAST:event_btnSearch2ActionPerformed

    private void btnClearActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnClearActionPerformed
        fieldPatientFullNameDoctor.setText("");
        if (doctorPatientSorter != null) {
            doctorPatientSorter.setRowFilter(null);
        }
        tableDoctorPatientList.clearSelection();
        reloadDoctorData();
        fieldPatientFullNameDoctor.requestFocus();
    }//GEN-LAST:event_btnClearActionPerformed

    private void btnViewFullFeedbackActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnViewFullFeedbackActionPerformed
        int selectedViewRow = tableFeedbacks.getSelectedRow();

        if (selectedViewRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a feedback row first.");
            return;
        }

        int selectedModelRow = tableFeedbacks.convertRowIndexToModel(selectedViewRow);
        String fullMessage = String.valueOf(tableFeedbacks.getModel().getValueAt(selectedModelRow, 1));

        if (fullMessage == null || fullMessage.trim().isEmpty() || "null".equalsIgnoreCase(fullMessage.trim())) {
            JOptionPane.showMessageDialog(this, "No feedback message found for the selected row.", "Full Feedback", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        JOptionPane.showMessageDialog(this, fullMessage, "Full Feedback", JOptionPane.INFORMATION_MESSAGE);
    }//GEN-LAST:event_btnViewFullFeedbackActionPerformed

    private void btnSearchFullNamePatientActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnSearchFullNamePatientActionPerformed
        String userSearch = fieldSearchPatient.getText().trim();

        javax.swing.table.DefaultTableModel model =
            (javax.swing.table.DefaultTableModel) patientListAdmin.getModel();

        if (adminPatientSorter == null || adminPatientSorter.getModel() != model) {
            adminPatientSorter = new javax.swing.table.TableRowSorter<>(model);
            patientListAdmin.setRowSorter(adminPatientSorter);
        }

        if (userSearch.isEmpty()) {
            adminPatientSorter.setRowFilter(null);
            return;
        }

        adminPatientSorter.setRowFilter(
            javax.swing.RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(userSearch), 0)
        );
    }//GEN-LAST:event_btnSearchFullNamePatientActionPerformed

    private void btnClearPatientSearchFullNameActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnClearPatientSearchFullNameActionPerformed
        fieldSearchPatient.setText("");

        if (adminPatientSorter != null) {
            adminPatientSorter.setRowFilter(null);
        }

        patientListAdmin.clearSelection();
        fieldSearchPatient.requestFocus();
    }//GEN-LAST:event_btnClearPatientSearchFullNameActionPerformed

    private void btnSearchFullNameActivityLogActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnSearchFullNameActivityLogActionPerformed
        String userSearch = fieldSearchActivityLog.getText().trim();

        javax.swing.table.DefaultTableModel model =
            (javax.swing.table.DefaultTableModel) tableActivityLog.getModel();

        if (activityLogSorter == null || activityLogSorter.getModel() != model) {
            activityLogSorter = new javax.swing.table.TableRowSorter<>(model);
            tableActivityLog.setRowSorter(activityLogSorter);
        }

        if (userSearch.isEmpty()) {
            activityLogSorter.setRowFilter(null);
            return;
        }

        activityLogSorter.setRowFilter(
            javax.swing.RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(userSearch), 0)
        );
    }//GEN-LAST:event_btnSearchFullNameActivityLogActionPerformed

    private void btnClearFullNameActivityLogActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnClearFullNameActivityLogActionPerformed
        fieldSearchActivityLog.setText("");

        if (activityLogSorter != null) {
            activityLogSorter.setRowFilter(null);
        }

        tableActivityLog.clearSelection();
        fieldSearchActivityLog.requestFocus();
    }//GEN-LAST:event_btnClearFullNameActivityLogActionPerformed

    private void btnSearchFullNameFeedbackActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnSearchFullNameFeedbackActionPerformed
        String userSearch = fieldSearchFullNameFeedback.getText().trim();

        javax.swing.table.DefaultTableModel model =
            (javax.swing.table.DefaultTableModel) tableFeedbacks.getModel();

        if (feedbackSorter == null || feedbackSorter.getModel() != model) {
            feedbackSorter = new javax.swing.table.TableRowSorter<>(model);
            tableFeedbacks.setRowSorter(feedbackSorter);
        }

        if (userSearch.isEmpty()) {
            feedbackSorter.setRowFilter(null);
            return;
        }

        feedbackSorter.setRowFilter(
            javax.swing.RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(userSearch), 0)
        );
    }//GEN-LAST:event_btnSearchFullNameFeedbackActionPerformed

    private void btnClearFullNameSearchFeedbackActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnClearFullNameSearchFeedbackActionPerformed
        fieldSearchFullNameFeedback.setText("");

        if (feedbackSorter != null) {
            feedbackSorter.setRowFilter(null);
        }

        tableFeedbacks.clearSelection();
        fieldSearchFullNameFeedback.requestFocus();
    }//GEN-LAST:event_btnClearFullNameSearchFeedbackActionPerformed

    @Override
    public void dispose() {
        stopAutoRefresh();
        super.dispose();
    }

    
    /**
     * @param args the command line arguments
     */
    public static void main(String args[]) {
        /* Set the Nimbus look and feel */
        //<editor-fold defaultstate="collapsed" desc=" Look and feel setting code (optional) ">
        /* If Nimbus (introduced in Java SE 6) is not available, stay with the default look and feel.
         * For details see http://download.oracle.com/javase/tutorial/uiswing/lookandfeel/plaf.html 
         */
        
        try {
            for (javax.swing.UIManager.LookAndFeelInfo info : javax.swing.UIManager.getInstalledLookAndFeels()) {
                if ("Windows".equals(info.getName())) {
                    javax.swing.UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch (ClassNotFoundException ex) {
            java.util.logging.Logger.getLogger(MainFrame.class.getName()).log(java.util.logging.Level.SEVERE, null, ex);
        } catch (InstantiationException ex) {
            java.util.logging.Logger.getLogger(MainFrame.class.getName()).log(java.util.logging.Level.SEVERE, null, ex);
        } catch (IllegalAccessException ex) {
            java.util.logging.Logger.getLogger(MainFrame.class.getName()).log(java.util.logging.Level.SEVERE, null, ex);
        } catch (javax.swing.UnsupportedLookAndFeelException ex) {
            java.util.logging.Logger.getLogger(MainFrame.class.getName()).log(java.util.logging.Level.SEVERE, null, ex);
        }
        //</editor-fold>

        /* Create and display the form */
        java.awt.EventQueue.invokeLater(new Runnable() {
            public void run() {
                new MainFrame().setVisible(true);
            }
        });
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JPanel accounts;
    private javax.swing.JPanel addpatient;
    private javax.swing.JPanel addpatient1;
    private javax.swing.JPanel adminDashBoard;
    private javax.swing.JButton backToLoginBtn;
    private javax.swing.JButton btnAddNotes;
    private javax.swing.JButton btnAdminSettings;
    private javax.swing.JButton btnApproveAccount;
    private javax.swing.JButton btnAssignPatient;
    private javax.swing.JButton btnAssignSpecialization;
    private javax.swing.JButton btnBack;
    private javax.swing.JButton btnBackToCreateAccount;
    private javax.swing.JButton btnChangePassword;
    private javax.swing.JButton btnChangePatientStatusAsDoctor;
    private javax.swing.JButton btnClear;
    private javax.swing.JButton btnClear1;
    private javax.swing.JButton btnClear2;
    private javax.swing.JButton btnClear3;
    private javax.swing.JButton btnClearFullNameActivityLog;
    private javax.swing.JButton btnClearFullNameSearchFeedback;
    private javax.swing.JButton btnClearPatientSearchFullName;
    private javax.swing.JButton btnCreateAccount1;
    private javax.swing.JButton btnDeleteAccount;
    private javax.swing.JButton btnDeletePatient;
    private javax.swing.JButton btnDeletePatientRecep;
    private javax.swing.JButton btnFeedBack;
    private javax.swing.JButton btnLogOut;
    private javax.swing.JButton btnLogin;
    private javax.swing.JButton btnMinusAge;
    private javax.swing.JButton btnMyCreateAccount;
    private javax.swing.JButton btnPlusAge;
    private javax.swing.JButton btnRecepSettings;
    private javax.swing.JButton btnRegisterPatient;
    private javax.swing.JButton btnRejectAccount;
    private javax.swing.JButton btnResendVerificationCode;
    private javax.swing.JButton btnSearch;
    private javax.swing.JButton btnSearch1;
    private javax.swing.JButton btnSearch2;
    private javax.swing.JButton btnSearchFullNameActivityLog;
    private javax.swing.JButton btnSearchFullNameFeedback;
    private javax.swing.JButton btnSearchFullNamePatient;
    private javax.swing.JButton btnSearchPatientUserNameAlterTable;
    private javax.swing.JButton btnSettingsDoctor;
    private javax.swing.JRadioButton btnShowPassword;
    private javax.swing.JRadioButton btnShowPassword1;
    private javax.swing.JButton btnVefiryEmail1;
    private javax.swing.JButton btnVerifyEmail;
    private javax.swing.JButton btnViewFullFeedback;
    private javax.swing.JButton btnViewMyIntakeNotesFromSelectedPatient;
    private javax.swing.JButton btnViewReceptionistNotes;
    private javax.swing.JButton btwViewnotes;
    private javax.swing.JComboBox<String> comboAvailableDoctors;
    private javax.swing.JComboBox<String> comboPatientGender;
    private javax.swing.JComboBox<String> comboPatientNoDoctor;
    private javax.swing.JComboBox<String> comboPatientStatus;
    private javax.swing.JComboBox<String> comboSpecialization;
    private javax.swing.JPanel createPage;
    private javax.swing.JPanel doctorDashBoard;
    private javax.swing.JPanel doctors;
    private javax.swing.JComboBox<String> fieldAccountType;
    private javax.swing.JTextField fieldEmail;
    private javax.swing.JTextField fieldEmail2;
    private javax.swing.JTextField fieldIntakeNotes;
    private javax.swing.JPasswordField fieldPassword;
    private javax.swing.JPasswordField fieldPassword1;
    private javax.swing.JTextField fieldPatientAge;
    private javax.swing.JTextField fieldPatientFullNameDoctor;
    private javax.swing.JTextField fieldPatientFullname;
    private javax.swing.JTextField fieldPin;
    private javax.swing.JTextField fieldSearchActivityLog;
    private javax.swing.JTextField fieldSearchFullNameFeedback;
    private javax.swing.JTextField fieldSearchPatient;
    private javax.swing.JTextField fieldSearchPatientUserName;
    private javax.swing.JTextField fieldUsername;
    private javax.swing.JTextField fieldUsername1;
    private javax.swing.JButton imgButton1;
    private javax.swing.JButton imgButton2;
    private javax.swing.JButton imgButton3;
    private javax.swing.JButton imgButton4;
    private javax.swing.JButton imgButton5;
    private javax.swing.JButton imgButton6;
    private javax.swing.JButton imgButton7;
    private javax.swing.JButton imgButtonDesign1;
    private javax.swing.JLabel jLabel1;
    private javax.swing.JLabel jLabel10;
    private javax.swing.JLabel jLabel11;
    private javax.swing.JLabel jLabel12;
    private javax.swing.JLabel jLabel13;
    private javax.swing.JLabel jLabel14;
    private javax.swing.JLabel jLabel15;
    private javax.swing.JLabel jLabel16;
    private javax.swing.JLabel jLabel2;
    private javax.swing.JLabel jLabel3;
    private javax.swing.JLabel jLabel4;
    private javax.swing.JLabel jLabel5;
    private javax.swing.JLabel jLabel6;
    private javax.swing.JLabel jLabel7;
    private javax.swing.JLabel jLabel8;
    private javax.swing.JLabel jLabel9;
    private javax.swing.JPanel jPanel1;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JScrollPane jScrollPane2;
    private javax.swing.JScrollPane jScrollPane3;
    private javax.swing.JScrollPane jScrollPane4;
    private javax.swing.JScrollPane jScrollPane5;
    private javax.swing.JScrollPane jScrollPane6;
    private javax.swing.JScrollPane jScrollPane7;
    private javax.swing.JScrollPane jScrollPane8;
    private javax.swing.JTabbedPane jTabbedPane1;
    private javax.swing.JTabbedPane jTabbedPane2;
    private javax.swing.JTabbedPane jTabbedPane3;
    private javax.swing.JLabel jlabel;
    private javax.swing.JLabel jlabel1;
    private javax.swing.JLabel jlabel10;
    private javax.swing.JLabel jlabel11;
    private javax.swing.JLabel jlabel12;
    private javax.swing.JLabel jlabel13;
    private javax.swing.JLabel jlabel14;
    private javax.swing.JLabel jlabel15;
    private javax.swing.JLabel jlabel16;
    private javax.swing.JLabel jlabel17;
    private javax.swing.JLabel jlabel18;
    private javax.swing.JLabel jlabel19;
    private javax.swing.JLabel jlabel2;
    private javax.swing.JLabel jlabel20;
    private javax.swing.JLabel jlabel3;
    private javax.swing.JLabel jlabel33;
    private javax.swing.JLabel jlabel34;
    private javax.swing.JLabel jlabel35;
    private javax.swing.JLabel jlabel36;
    private javax.swing.JLabel jlabel37;
    private javax.swing.JLabel jlabel38;
    private javax.swing.JLabel jlabel39;
    private javax.swing.JLabel jlabel4;
    private javax.swing.JLabel jlabel40;
    private javax.swing.JLabel jlabel41;
    private javax.swing.JLabel jlabel42;
    private javax.swing.JLabel jlabel43;
    private javax.swing.JLabel jlabel44;
    private javax.swing.JLabel jlabel45;
    private javax.swing.JLabel jlabel46;
    private javax.swing.JLabel jlabel47;
    private javax.swing.JLabel jlabel48;
    private javax.swing.JLabel jlabel5;
    private javax.swing.JLabel jlabel50;
    private javax.swing.JLabel jlabel51;
    private javax.swing.JLabel jlabel54;
    private javax.swing.JLabel jlabel6;
    private javax.swing.JLabel jlabel7;
    private javax.swing.JLabel jlabel8;
    private javax.swing.JLabel jlabel9;
    private javax.swing.JTextField labelAccountRoleSettings;
    private javax.swing.JLabel labelClinicSync;
    private javax.swing.JLabel labelDoctorSpecialization;
    private javax.swing.JLabel labelEmail;
    private javax.swing.JLabel labelEmail1;
    private javax.swing.JLabel labelEmail2;
    private javax.swing.JTextField labelEmailSettigns;
    private javax.swing.JLabel labelHomePageAdmin;
    private javax.swing.JPasswordField labelNewPass1;
    private javax.swing.JPasswordField labelNewPass2;
    private javax.swing.JPasswordField labelOldPass;
    private javax.swing.JLabel labelReceptionistHomePage;
    private javax.swing.JTextField labelUsernameSettings;
    private javax.swing.JLabel labelWelcomeDoctor;
    private javax.swing.JLabel lableCreateAccount;
    private javax.swing.JLabel lableCreateAccount1;
    private javax.swing.JPanel loginPage;
    private javax.swing.JPanel mainPanel;
    private javax.swing.JPanel patientList;
    private javax.swing.JTable patientListAdmin;
    private javax.swing.JPanel patientlist1;
    private javax.swing.JRadioButton radioShowPassword;
    private javax.swing.JPanel receptionist;
    private javax.swing.JPanel receptionistDashBoard;
    private javax.swing.JTextField searchAccountfield1;
    private javax.swing.JTextField searchDoctorField;
    private javax.swing.JPanel settingsPage;
    private javax.swing.JTable tableAccount;
    private javax.swing.JTable tableAccount1;
    private javax.swing.JTable tableActivityLog;
    private javax.swing.JTable tableDoctorPatientList;
    private javax.swing.JTable tableDoctorsRecep;
    private javax.swing.JTable tableFeedbacks;
    private javax.swing.JTable tablePatientListRecep;
    private javax.swing.JPanel verifyEmail;
    private javax.swing.JLabel warningLabelEmail;
    private javax.swing.JLabel warningLabelPassword;
    private javax.swing.JLabel warningLabelUsername;
    // End of variables declaration//GEN-END:variables
}
