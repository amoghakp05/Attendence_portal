package com.attendance.portal.web;

import com.attendance.portal.dto.Dto.*;
import com.attendance.portal.service.AttendanceService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;

/** Endpoints for marking/editing attendance, student view, reports, and CSV export. */
@RestController
@RequestMapping("/api/attendance")
public class AttendanceController {

    private final AttendanceService service;

    public AttendanceController(AttendanceService service) {
        this.service = service;
    }

    @GetMapping
    public SessionResponse getSession(
            @RequestParam Long classId,
            @RequestParam Long courseId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            HttpServletRequest req) {
        Auth.requireStaff(req);
        return service.getSession(classId, courseId, date);
    }

    @PostMapping
    public Map<String, Object> save(@RequestBody SaveAttendanceRequest body, HttpServletRequest req) {
        SessionUser me = Auth.requireStaff(req);
        int saved = service.saveAttendance(body, me.userId());
        return Map.of("status", "saved", "count", saved);
    }

    @GetMapping("/student/{usn}")
    public StudentOverview forStudent(
            @PathVariable String usn,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            HttpServletRequest req) {
        SessionUser me = Auth.requireLogin(req);
        boolean staff = "ADMIN".equals(me.role()) || "TEACHER".equals(me.role());
        if (!staff && (me.usn() == null || !me.usn().equalsIgnoreCase(usn.trim()))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only view your own attendance.");
        }
        return service.studentSummary(usn, from, to);
    }

    @GetMapping("/reports")
    public ReportResponse reports(
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) Long studentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            HttpServletRequest req) {
        Auth.requireStaff(req);
        return service.buildReport(classId, courseId, studentId, from, to);
    }

    @GetMapping("/reports/export")
    public ResponseEntity<byte[]> exportCsv(
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) Long studentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            HttpServletRequest req) {
        Auth.requireStaff(req);
        String csv = service.exportReportCsv(classId, courseId, studentId, from, to);
        var utf8 = Objects.requireNonNull(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"attendance-report.csv\"")
                .contentType(new MediaType("text", "csv", utf8))
                .body(csv.getBytes(utf8));
    }
}
