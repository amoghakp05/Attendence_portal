package com.attendance.portal.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;
import java.util.List;

/** Request and response DTOs shared between REST controllers and the frontend. */
public final class Dto {
    private Dto() { }

    public record LoginRequest(String username, String password, String role) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record LoginResponse(Long userId, String name, String role, String usn) { }

    public record ClassDto(Long id, String name) { }

    public record CourseDto(Long id, String code, String name) { }

    public record TeacherDto(Long id, String username, String fullName) { }

    public record TeacherSaveRequest(String username, String fullName, String password) { }

    public record StudentDto(Long id, String usn, String name, Long classId, String className) { }

    public record StudentSaveRequest(String usn, String name, Long classId, String password) { }

    public record AttendanceEntry(Long studentId, String usn, String name, String status) { }

    public record SessionResponse(boolean alreadyMarked, List<AttendanceEntry> records) { }

    public record SaveEntry(Long studentId, String status) { }

    public record SaveAttendanceRequest(Long classId, Long courseId, LocalDate date, List<SaveEntry> records) { }

    public record StudentSubjectSummary(
            Long courseId, String courseCode, String courseName,
            long present, long late, long absent, long attended, long total,
            double percentage, boolean below75) { }

    public record StudentOverview(
            String usn, String name, String className,
            long present, long late, long absent, long attended, long total,
            double percentage, boolean below75, List<StudentSubjectSummary> subjects) { }

    public record StudentReportRow(
            Long studentId, String usn, String name, String className,
            long present, long late, long absent, long attended, long total,
            double percentage, boolean below75) { }

    public record SubjectReportRow(
            Long courseId, String courseCode, String courseName,
            long present, long late, long absent, long attended, long total,
            double percentage, boolean below75) { }

    public record DetailRow(
            LocalDate date, String usn, String studentName, String className,
            String courseCode, String courseName, String status, String markedBy) { }

    public record ReportResponse(
            List<StudentReportRow> byStudent,
            List<SubjectReportRow> bySubject,
            List<DetailRow> records) { }
}
