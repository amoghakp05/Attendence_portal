package com.attendance.portal.web;

import com.attendance.portal.dto.Dto.ClassDto;
import com.attendance.portal.dto.Dto.CourseDto;
import com.attendance.portal.dto.Dto.StudentDto;
import com.attendance.portal.service.AdminService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Read-only lookup endpoints used by Teacher and Student views. */
@RestController
@RequestMapping("/api")
public class LookupController {

    private final AdminService adminService;

    public LookupController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/classes")
    public List<ClassDto> classes(HttpServletRequest req) {
        Auth.requireLogin(req);
        return adminService.listClasses();
    }

    @GetMapping("/courses")
    public List<CourseDto> courses(HttpServletRequest req) {
        Auth.requireLogin(req);
        return adminService.listCourses();
    }

    @GetMapping("/students")
    public List<StudentDto> students(@RequestParam(required = false) Long classId, HttpServletRequest req) {
        Auth.requireStaff(req);
        return adminService.listStudents(classId);
    }
}
