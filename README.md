# Student Attendance Portal

A college mini-project web application separated cleanly into **`frontend/`** and **`backend/`** directories, with a one-click Windows starter script that automatically picks an unused port (default `8095`, avoiding `8080`/`3000`/`5000` collisions) and opens the browser.

## Project Structure
```text
attendance-portal/
├── frontend/               # Segregated client UI (HTML, CSS, JS)
│   ├── index.html
│   ├── css/styles.css
│   └── js/app.js
├── backend/                # Java 17 + Spring Boot 3.4.1 REST API + JPA + H2/MySQL
│   ├── pom.xml
│   ├── data/               # Local H2 database files (auto-created)
│   └── src/
├── start-portal.bat        # Double-click starter: starts server on free port & opens browser
├── start-portal.ps1        # Port-check + auto-build + auto-open browser launcher
├── Dockerfile              # Multi-stage Docker build (backend JAR + frontend)
└── README.md
```

## Quick Start (One-Click Starter)
Double-click **`start-portal.bat`** (or run `.\start-portal.bat` in PowerShell/CMD):
1. Checks for a free port starting at **`8095`** (if `8095` is used by another project, picks `8096`, `8097`, etc.).
2. Builds `backend/target/portal-1.0.0.jar` automatically if needed.
3. Starts the server and **automatically opens `http://localhost:<port>`** in your browser.
4. Keep that window open while using the app; press `Ctrl + C` or close the window to stop.

## Manual Run (Without Starter Script)
Requires **Java 17+** and **Maven 3.9+**:

```powershell
cd backend
mvn clean package
java -jar target/portal-1.0.0.jar
```
Open **http://localhost:8095**. *(Override port via `$env:PORT=8099` before running.)*

## Run With Docker
```bash
docker build -t attendance-portal .
docker run -p 8095:8095 attendance-portal
```
Open **http://localhost:8095**.

## Default Login Credentials
| Role | Username / USN | Password | Notes |
|------|----------------|----------|-------|
| **Admin** | `admin` | `admin123` | Override with `ADMIN_USER` / `ADMIN_PASSWORD` |
| **Teacher** | `teacher1` (or `teacher2`) | `teacher123` | Created by default seeder |
| **Student** | Any USN in `students.csv` (e.g. `1ST25AI013`, `1ST25AI001`) | `student123` | `1ST25AI013` and `1ST25AI028` are seeded below 75% |

## Features
- **BCrypt Passwords & Session Roles:** Separate **Admin**, **Teacher**, and **Student** logins with server-enforced access control.
- **Admin CRUD:** Add, edit, and delete **Students**, **Teachers**, **Courses/Subjects**, and **Classes/Sections**.
- **Teacher Attendance:** Select Class + Course + Date; mark **Present / Late / Absent**; load and edit saved attendance for a date; prevent duplicate records.
- **Student View:** View own attendance, subject-wise counts & percentages, date-range filter, and **`< 75%` shortage warnings**.
- **Reports & CSV Export:** Filter attendance by student, subject, class, and date range, and export `.csv`.

## Database Details
- **Default (local):** Embedded **H2 file database** stored at `backend/data/attendance`.
- **Schema:** Explicit SQL tables in `backend/src/main/resources/schema.sql` (`classes`, `courses`, `users`, `students`, `attendance_records`) with foreign keys and `uk_attendance_student_course_date`; validated by Hibernate (`ddl-auto=validate`).
- **MySQL (optional deployment):** Set `DB_URL=jdbc:mysql://HOST:3306/attendance`, `DB_USER`, and `DB_PASSWORD`.
