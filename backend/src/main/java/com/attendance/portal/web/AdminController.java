package com.attendance.portal.web;

import com.attendance.portal.dto.Dto.*;
import com.attendance.portal.service.AdminService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Admin-only REST endpoints for managing classes, courses, teachers, and students. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    // ---------- Classes ----------

    @GetMapping("/classes")
    public List<ClassDto> listClasses(HttpServletRequest req) {
        Auth.requireAdmin(req);
        return adminService.listClasses();
    }

    @PostMapping("/classes")
    public ClassDto createClass(@RequestBody ClassDto body, HttpServletRequest req) {
        Auth.requireAdmin(req);
        return adminService.createClass(body);
    }

    @PutMapping("/classes/{id}")
    public ClassDto updateClass(@PathVariable Long id, @RequestBody ClassDto body, HttpServletRequest req) {
        Auth.requireAdmin(req);
        return adminService.updateClass(id, body);
    }

    @DeleteMapping("/classes/{id}")
    public Map<String, String> deleteClass(@PathVariable Long id, HttpServletRequest req) {
        Auth.requireAdmin(req);
        adminService.deleteClass(id);
        return Map.of("status", "removed");
    }

    // ---------- Courses ----------

    @GetMapping("/courses")
    public List<CourseDto> listCourses(HttpServletRequest req) {
        Auth.requireAdmin(req);
        return adminService.listCourses();
    }

    @PostMapping("/courses")
    public CourseDto createCourse(@RequestBody CourseDto body, HttpServletRequest req) {
        Auth.requireAdmin(req);
        return adminService.createCourse(body);
    }

    @PutMapping("/courses/{id}")
    public CourseDto updateCourse(@PathVariable Long id, @RequestBody CourseDto body, HttpServletRequest req) {
        Auth.requireAdmin(req);
        return adminService.updateCourse(id, body);
    }

    @DeleteMapping("/courses/{id}")
    public Map<String, String> deleteCourse(@PathVariable Long id, HttpServletRequest req) {
        Auth.requireAdmin(req);
        adminService.deleteCourse(id);
        return Map.of("status", "removed");
    }

    // ---------- Teachers ----------

    @GetMapping("/teachers")
    public List<TeacherDto> listTeachers(HttpServletRequest req) {
        Auth.requireAdmin(req);
        return adminService.listTeachers();
    }

    @PostMapping("/teachers")
    public TeacherDto createTeacher(@RequestBody TeacherSaveRequest body, HttpServletRequest req) {
        Auth.requireAdmin(req);
        return adminService.createTeacher(body);
    }

    @PutMapping("/teachers/{id}")
    public TeacherDto updateTeacher(@PathVariable Long id, @RequestBody TeacherSaveRequest body, HttpServletRequest req) {
        Auth.requireAdmin(req);
        return adminService.updateTeacher(id, body);
    }

    @DeleteMapping("/teachers/{id}")
    public Map<String, String> deleteTeacher(@PathVariable Long id, HttpServletRequest req) {
        Auth.requireAdmin(req);
        adminService.deleteTeacher(id);
        return Map.of("status", "removed");
    }

    // ---------- Students ----------

    @GetMapping("/students")
    public List<StudentDto> listStudents(@RequestParam(required = false) Long classId, HttpServletRequest req) {
        Auth.requireAdmin(req);
        return adminService.listStudents(classId);
    }

    @PostMapping("/students")
    public StudentDto createStudent(@RequestBody StudentSaveRequest body, HttpServletRequest req) {
        Auth.requireAdmin(req);
        return adminService.createStudent(body);
    }

    @PutMapping("/students/{id}")
    public StudentDto updateStudent(@PathVariable Long id, @RequestBody StudentSaveRequest body, HttpServletRequest req) {
        Auth.requireAdmin(req);
        return adminService.updateStudent(id, body);
    }

    @DeleteMapping("/students/{id}")
    public Map<String, String> deleteStudent(@PathVariable Long id, HttpServletRequest req) {
        Auth.requireAdmin(req);
        adminService.deleteStudent(id);
        return Map.of("status", "removed");
    }
}
