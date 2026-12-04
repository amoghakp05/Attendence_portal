package com.attendance.portal.config;

import com.attendance.portal.model.*;
import com.attendance.portal.repo.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Seeds initial classes, courses, Admin/Teacher/Student accounts, and sample attendance. */
@Component
public class DataSeeder implements CommandLineRunner {

    private final SchoolClassRepository classes;
    private final CourseRepository courses;
    private final UserRepository users;
    private final StudentRepository students;
    private final AttendanceRepository attendance;
    private final PasswordEncoder encoder;

    @Value("${app.admin.username}")
    private String adminUsername;

    @Value("${app.admin.password}")
    private String adminPassword;

    @Value("${app.admin.name}")
    private String adminName;

    @Value("${app.student.default-password:student123}")
    private String studentDefaultPassword;

    public DataSeeder(SchoolClassRepository classes, CourseRepository courses,
                      UserRepository users, StudentRepository students,
                      AttendanceRepository attendance, PasswordEncoder encoder) {
        this.classes = classes;
        this.courses = courses;
        this.users = users;
        this.students = students;
        this.attendance = attendance;
        this.encoder = encoder;
    }

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        if (users.count() == 0) {
            seedUsers();
        }
        List<SchoolClass> classList = classes.count() == 0
                ? seedClasses()
                : classes.findAllByOrderByNameAsc();

        List<Course> courseList = courses.count() == 0
                ? seedCourses()
                : courses.findAllByOrderByCodeAsc();

        List<Student> studentList = students.count() == 0
                ? seedStudents(classList)
                : students.findAllWithClassOrderByUsnAsc();

        if (attendance.count() == 0 && !studentList.isEmpty() && !courseList.isEmpty()) {
            User teacher = users.findByRoleOrderByFullNameAsc(Role.TEACHER).stream().findFirst().orElse(null);
            seedAttendance(studentList, courseList, teacher);
        }
    }

    private void seedUsers() {
        users.save(new User(adminUsername.toLowerCase(), encoder.encode(adminPassword), adminName, Role.ADMIN));
        users.save(new User("teacher1", encoder.encode("teacher123"), "Prof. Ananya Rao", Role.TEACHER));
        users.save(new User("teacher2", encoder.encode("teacher123"), "Prof. Karthik M", Role.TEACHER));
    }

    private List<SchoolClass> seedClasses() {
        return classes.saveAll(List.of(
                new SchoolClass("AI - Sem 3 - A"),
                new SchoolClass("AI - Sem 3 - B")
        ));
    }

    private List<Course> seedCourses() {
        return courses.saveAll(List.of(
                new Course("BCS301", "PSB (Probability & Statistics)"),
                new Course("BCS302", "Java (OOP with Java)"),
                new Course("BCS303", "DDCO (Digital Design & Computer Org)"),
                new Course("BCS304", "OS (Operating Systems)"),
                new Course("BCS305", "DSA (Data Structures)"),
                new Course("BCSL306", "DSA Lab"),
                new Course("BCSL307", "OOPS Lab (Java)"),
                new Course("BCSL308", "Git Lab"),
                new Course("BPROJ309", "Community Project"),
                new Course("BNSS310", "NSS")
        ));
    }

    private List<Student> seedStudents(List<SchoolClass> classList) throws Exception {
        SchoolClass secA = classList.get(0);
        SchoolClass secB = classList.size() > 1 ? classList.get(1) : secA;
        String hashedStudentPwd = encoder.encode(studentDefaultPassword);

        List<Student> saved = new ArrayList<>();
        int index = 0;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new ClassPathResource("students.csv").getInputStream(), StandardCharsets.UTF_8))) {
            r.readLine(); // skip header
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isBlank()) continue;
                String[] parts = line.split(",", 2);
                if (parts.length < 2) continue;
                String usn = parts[0].trim().toUpperCase();
                String name = parts[1].trim();
                SchoolClass assignedClass = (index < 27) ? secA : secB;
                User studentUser = users.save(new User(usn, hashedStudentPwd, name, Role.STUDENT));
                saved.add(students.save(new Student(usn, name, assignedClass, studentUser)));
                index++;
            }
        }
        return saved;
    }

    private void seedAttendance(List<Student> studentList, List<Course> courseList, User teacher) {
        Random rng = new Random(42L);
        List<AttendanceRecord> batch = new ArrayList<>(studentList.size() * courseList.size() * 12);
        for (Student s : studentList) {
            boolean lowAttendance = s.getUsn().endsWith("013") || s.getUsn().endsWith("028");
            double absentCutoff = lowAttendance ? 0.45 : 0.15;
            for (Course c : courseList) {
                for (int day = 10; day <= 21; day++) {
                    double roll = rng.nextDouble();
                    AttendanceStatus status;
                    if (roll < absentCutoff) {
                        status = AttendanceStatus.ABSENT;
                    } else if (roll < absentCutoff + 0.08) {
                        status = AttendanceStatus.LATE;
                    } else {
                        status = AttendanceStatus.PRESENT;
                    }
                    batch.add(new AttendanceRecord(s, c, teacher, LocalDate.of(2026, 11, day), status));
                }
            }
        }
        attendance.saveAll(batch);
    }
}
