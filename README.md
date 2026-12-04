# Clinic Sync

Clinic Sync is a Java desktop application for managing a clinic's patient queue and day-to-day workflow. It connects to a MySQL database and provides separate workspaces for administrators, receptionists, and doctors.

## How the system works

Clinic Sync is a desktop client backed by a shared MySQL database. The Java application connects to MySQL through JDBC, so the receptionist and doctor workspaces read and update the same patient records. The workspace shown after login depends on the signed-in account's role.

### Account lifecycle

1. A user creates an account with a name, email address, password, and role.
2. Clinic Sync emails a six-digit verification code to the supplied address. The user enters the code in the app to verify the email. A new code can be requested if needed.
3. An administrator reviews the account and approves or rejects it. A user cannot sign in until both email verification and administrator approval are complete.
4. Doctor accounts also need a specialization assigned by an administrator before they can be approved.
5. When login succeeds, Clinic Sync opens the matching Admin, Receptionist, or Doctor dashboard. Passwords are stored as bcrypt hashes rather than plain text.

### Patient and queue workflow

1. A receptionist registers a patient with their name, gender, age, and intake notes.
2. The patient appears in the shared patient list as unassigned. The receptionist selects an available doctor and assigns the patient.
3. Clinic Sync assigns the next queue number for that doctor and sets the initial patient status to **Pending / Queued**.
4. The assigned doctor sees the patient in their queue, can update the status, and can add or review doctor notes. The doctor can also read the receptionist's intake notes.
5. Receptionists and doctors can search their patient lists. Both workspaces provide an option to remove a patient record.

The dashboards reload their role-specific data when opened and refresh automatically every 60 seconds while signed in. Key activities, including patient registration, assignment, status changes, and doctor-note updates, are recorded in the activity log.

## Roles and responsibilities

| Role | Main responsibilities |
| --- | --- |
| **Administrator** | Review and search accounts; approve eligible accounts, reject accounts to revoke access, or delete non-admin accounts; assign doctor specializations; review patient records; search activity logs; and read submitted feedback. A doctor must have a specialization before approval. |
| **Receptionist** | View registered doctors and their patient counts; register patients and record intake notes; assign unassigned patients to available doctors; view the patient list and search it by name; review intake notes for patients they created; and remove patient records. |
| **Doctor** | View and search the queue assigned to them; update a selected patient's status; add, update, or view doctor notes; read receptionist intake notes; and remove patient records from the queue. |

Receptionists and doctors can open account settings to change their password and submit feedback. Administrators can review feedback from their dashboard.

## Data managed by the application

The supplied MySQL schema includes tables for accounts, patients, activity logs, and feedback. Patient records contain demographic details, assigned doctor, queue number, status, receptionist intake notes, and doctor notes. Account records include the role, email-verification and approval states, and (for doctors) specialization.

Clinic Sync handles sensitive account and patient information. Use a secured database, grant database access only to trusted users, and protect the `.env` file and any database backups.

## Requirements

- JDK 24
- MySQL server
- SMTP account for email verification (Gmail with an app password is supported by the included configuration)

The project includes its Java dependencies in `jar/` and is configured as a NetBeans Ant project.

## Setup

1. Clone or download this project and open it in NetBeans.
2. Create a MySQL database named `clinicsync`, then import the provided schema from `dist/clinicsync.sql`.
3. Create a `.env` file in the project's working directory. When running the packaged JAR, place the file in the directory from which you launch the JAR (for the included distribution, that is `dist/`).
4. Set the database and SMTP values:

   ```dotenv
   database_URL=jdbc:mysql://localhost:3306/clinicsync
   database_User=your_mysql_user
   database_Password=your_mysql_password

   smtp_Host=smtp.gmail.com
   smtp_Port=587
   smtp_Email=your_sender_email
   smtp_Password=your_smtp_app_password
   ```

   Use the database URL, account, and SMTP settings for your environment. Keep `.env` private and do not commit real credentials.

## Run

### From NetBeans

Open the project and run it using NetBeans. The project is configured to launch `com.mycompany.clinic_system.MainFrame`.

### Build and run from a terminal

From the project directory, build with Ant:

```shell
ant clean jar
```

The application JAR is created at `dist/Clinic_Sync.jar`. With the required dependencies and `.env` available, launch it with:

```shell
java -jar dist/Clinic_Sync.jar
```

## Project layout

- `src/` — Java application source and UI resources
- `jar/` — bundled dependency JARs used by the Ant project
- `dist/` — packaged application and database schema
- `build.xml` — Ant build entry point

## Notes

- Account creation does not grant immediate access: email verification and administrator approval are both required.
- Removing a patient deletes that patient's record from the database. Confirm the correct record before removing it.
- The application requires its MySQL database and SMTP service to be reachable with the configured settings.
