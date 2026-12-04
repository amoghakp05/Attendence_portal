package com.attendance.portal.service;

import com.attendance.portal.dto.Dto.*;
import com.attendance.portal.model.*;
import com.attendance.portal.repo.*;
import com.attendance.portal.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/** Core business logic for marking/editing attendance, percentages, reports, and CSV export. */
@Service
public class AttendanceService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    public static final double MIN_ATTENDANCE_PERCENT = 75.0;

    private final AttendanceRepository attendance;
    private final StudentRepository students;
    private final CourseRepository courses;
    private final SchoolClassRepository classes;
    private final UserRepository users;

    public AttendanceService(AttendanceRepository attendance, StudentRepository students,
                             CourseRepository courses, SchoolClassRepository classes,
                             UserRepository users) {
        this.attendance = attendance;
        this.students = students;
        this.courses = courses;
        this.classes = classes;
        this.users = users;
    }

    /** Present and Late both count as attended; returns 0.0 when no classes exist. */
    public static double calculatePercentage(long present, long late, long total) {
        if (total <= 0) return 0.0;
        long attended = present + late;
        return Math.round((attended * 1000.0) / total) / 10.0;
    }

    /** Exact integer check avoids rounding surprises at the 75% boundary. */
    public static boolean isBelowThreshold(long present, long late, long total) {
        return total > 0 && ((present + late) * 100L) < (75L * total);
    }

    /** Loads students in a class with any saved attendance for (course, date) so teachers can mark or edit. */
    @Transactional(readOnly = true)
    public SessionResponse getSession(Long classId, Long courseId, LocalDate date) {
        if (classId == null || courseId == null || date == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Select class, course, and date.");
        }
        classes.findById(classId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Class not found."));
        courses.findById(courseId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Course not found."));

        List<Student> classStudents = students.findByClassIdOrderByUsnAsc(classId);
        Map<Long, AttendanceStatus> savedByStudent = new HashMap<>();
        for (AttendanceRecord r : attendance.findForClassCourseDate(classId, courseId, date)) {
            savedByStudent.put(r.getStudent().getId(), r.getStatus());
        }

        boolean alreadyMarked = !savedByStudent.isEmpty();
        List<AttendanceEntry> entries = classStudents.stream()
                .map(s -> new AttendanceEntry(
                        s.getId(),
                        s.getUsn(),
                        s.getName(),
                        savedByStudent.getOrDefault(s.getId(), AttendanceStatus.PRESENT).name()))
                .toList();

        return new SessionResponse(alreadyMarked, entries);
    }

    /** Creates or updates attendance for a class, course, and date without allowing duplicates. */
    @Transactional
    public int saveAttendance(SaveAttendanceRequest req, Long markerUserId) {
        if (req == null || req.classId() == null || req.courseId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose both a class and a course.");
        }
        if (req.date() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Pick a date first.");
        }
        if (req.date().isAfter(LocalDate.now(IST))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You cannot mark attendance for a future date.");
        }
        if (req.records() == null || req.records().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "No attendance records were sent.");
        }

        classes.findById(req.classId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Class not found."));
        Course course = courses.findById(req.courseId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Course not found."));
        User marker = markerUserId == null ? null : users.findById(markerUserId).orElse(null);

        Map<Long, Student> classStudentMap = new LinkedHashMap<>();
        for (Student s : students.findByClassIdOrderByUsnAsc(req.classId())) {
            classStudentMap.put(s.getId(), s);
        }

        Map<Long, AttendanceStatus> requested = new LinkedHashMap<>();
        for (SaveEntry entry : req.records()) {
            if (entry == null || entry.studentId() == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Each attendance entry must include a studentId.");
            }
            if (!classStudentMap.containsKey(entry.studentId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Student " + entry.studentId() + " is not in the selected class.");
            }
            if (requested.containsKey(entry.studentId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Duplicate student entry in request.");
            }
            requested.put(entry.studentId(), parseStatus(entry.status()));
        }

        Map<Long, AttendanceRecord> existingByStudent = new HashMap<>();
        for (AttendanceRecord r : attendance.findForClassCourseDate(req.classId(), req.courseId(), req.date())) {
            existingByStudent.put(r.getStudent().getId(), r);
        }

        List<AttendanceRecord> toSave = new ArrayList<>(requested.size());
        requested.forEach((studentId, status) -> {
            AttendanceRecord rec = existingByStudent.get(studentId);
            if (rec == null) {
                rec = new AttendanceRecord(classStudentMap.get(studentId), course, marker, req.date(), status);
            } else {
                rec.setStatus(status);
                rec.setMarkedBy(marker);
            }
            toSave.add(rec);
        });

        attendance.saveAll(toSave);
        return toSave.size();
    }

    /** Subject-wise summary and overall percentage for one student (supports optional date range). */
    @Transactional(readOnly = true)
    public StudentOverview studentSummary(String usn, LocalDate fromDate, LocalDate toDate) {
        validateDateRange(fromDate, toDate);
        String normalizedUsn = usn == null ? "" : usn.trim().toUpperCase();
        Student student = students.findByUsnIgnoreCase(normalizedUsn)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Student not found."));

        List<AttendanceRecord> records = attendance.findFiltered(null, null, student.getId(), fromDate, toDate);
        Map<Long, Counts> byCourse = new HashMap<>();
        Counts overall = new Counts();
        for (AttendanceRecord r : records) {
            overall.add(r.getStatus());
            byCourse.computeIfAbsent(r.getCourse().getId(), k -> new Counts()).add(r.getStatus());
        }

        List<StudentSubjectSummary> subjects = new ArrayList<>();
        for (Course c : courses.findAllByOrderByCodeAsc()) {
            Counts counts = byCourse.getOrDefault(c.getId(), new Counts());
            subjects.add(new StudentSubjectSummary(
                    c.getId(), c.getCode(), c.getName(),
                    counts.present, counts.late, counts.absent,
                    counts.attended(), counts.total(),
                    calculatePercentage(counts.present, counts.late, counts.total()),
                    isBelowThreshold(counts.present, counts.late, counts.total())
            ));
        }

        return new StudentOverview(
                student.getUsn(),
                student.getName(),
                student.getSchoolClass().getName(),
                overall.present,
                overall.late,
                overall.absent,
                overall.attended(),
                overall.total(),
                calculatePercentage(overall.present, overall.late, overall.total()),
                isBelowThreshold(overall.present, overall.late, overall.total()),
                subjects
        );
    }

    /** Aggregated reports by student, by subject, and detailed records matching optional filters. */
    @Transactional(readOnly = true)
    public ReportResponse buildReport(Long classId, Long courseId, Long studentId, LocalDate fromDate, LocalDate toDate) {
        validateDateRange(fromDate, toDate);
        List<AttendanceRecord> filtered = attendance.findFiltered(classId, courseId, studentId, fromDate, toDate);

        Map<Long, Counts> studentCounts = new HashMap<>();
        Map<Long, Counts> courseCounts = new HashMap<>();
        for (AttendanceRecord r : filtered) {
            studentCounts.computeIfAbsent(r.getStudent().getId(), k -> new Counts()).add(r.getStatus());
            courseCounts.computeIfAbsent(r.getCourse().getId(), k -> new Counts()).add(r.getStatus());
        }

        List<Student> studentScope = resolveStudentScope(classId, studentId);
        List<StudentReportRow> byStudent = studentScope.stream().map(s -> {
            Counts c = studentCounts.getOrDefault(s.getId(), new Counts());
            return new StudentReportRow(
                    s.getId(), s.getUsn(), s.getName(), s.getSchoolClass().getName(),
                    c.present, c.late, c.absent, c.attended(), c.total(),
                    calculatePercentage(c.present, c.late, c.total()),
                    isBelowThreshold(c.present, c.late, c.total())
            );
        }).toList();

        List<Course> courseScope = resolveCourseScope(courseId);
        List<SubjectReportRow> bySubject = courseScope.stream().map(cr -> {
            Counts c = courseCounts.getOrDefault(cr.getId(), new Counts());
            return new SubjectReportRow(
                    cr.getId(), cr.getCode(), cr.getName(),
                    c.present, c.late, c.absent, c.attended(), c.total(),
                    calculatePercentage(c.present, c.late, c.total()),
                    isBelowThreshold(c.present, c.late, c.total())
            );
        }).toList();

        List<DetailRow> detailRows = filtered.stream().map(r -> new DetailRow(
                r.getDate(),
                r.getStudent().getUsn(),
                r.getStudent().getName(),
                r.getStudent().getSchoolClass().getName(),
                r.getCourse().getCode(),
                r.getCourse().getName(),
                r.getStatus().name(),
                r.getMarkedBy() == null ? "System" : r.getMarkedBy().getFullName()
        )).toList();

        return new ReportResponse(byStudent, bySubject, detailRows);
    }

    /** Generates CSV bytes for filtered attendance records. */
    @Transactional(readOnly = true)
    public String exportReportCsv(Long classId, Long courseId, Long studentId, LocalDate fromDate, LocalDate toDate) {
        ReportResponse report = buildReport(classId, courseId, studentId, fromDate, toDate);
        StringBuilder sb = new StringBuilder();
        sb.append("Date,USN,Student Name,Class,Course Code,Course Name,Status,Marked By\n");
        for (DetailRow row : report.records()) {
            sb.append(csvCell(row.date().toString())).append(',')
              .append(csvCell(row.usn())).append(',')
              .append(csvCell(row.studentName())).append(',')
              .append(csvCell(row.className())).append(',')
              .append(csvCell(row.courseCode())).append(',')
              .append(csvCell(row.courseName())).append(',')
              .append(csvCell(row.status())).append(',')
              .append(csvCell(row.markedBy())).append('\n');
        }
        return sb.toString();
    }

    private List<Student> resolveStudentScope(Long classId, Long studentId) {
        if (studentId != null) {
            return students.findById(studentId)
                    .filter(s -> classId == null || s.getSchoolClass().getId().equals(classId))
                    .map(List::of)
                    .orElse(List.of());
        }
        return (classId != null)
                ? students.findByClassIdOrderByUsnAsc(classId)
                : students.findAllWithClassOrderByUsnAsc();
    }

    private List<Course> resolveCourseScope(Long courseId) {
        if (courseId != null) {
            return courses.findById(courseId).map(List::of).orElse(List.of());
        }
        return courses.findAllByOrderByCodeAsc();
    }

    private static AttendanceStatus parseStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Attendance status is required (PRESENT, ABSENT, or LATE).");
        }
        try {
            return AttendanceStatus.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status '" + raw + "'. Use PRESENT, ABSENT, or LATE.");
        }
    }

    private static void validateDateRange(LocalDate fromDate, LocalDate toDate) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "'From' date cannot be after 'To' date.");
        }
    }

    private static String csvCell(String value) {
        String safe = value == null ? "" : value;
        if (!safe.isEmpty() && "=+-@\t\r".indexOf(safe.charAt(0)) >= 0) {
            safe = "'" + safe;
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    private static final class Counts {
        long present;
        long late;
        long absent;

        void add(AttendanceStatus status) {
            switch (status) {
                case PRESENT -> present++;
                case LATE -> late++;
                case ABSENT -> absent++;
            }
        }

        long attended() { return present + late; }
        long total() { return present + late + absent; }
    }
}
