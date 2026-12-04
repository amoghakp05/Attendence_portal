package com.attendance.portal.service;

import com.attendance.portal.dto.Dto.LoginRequest;
import com.attendance.portal.model.Role;
import com.attendance.portal.model.Student;
import com.attendance.portal.model.User;
import com.attendance.portal.repo.StudentRepository;
import com.attendance.portal.repo.UserRepository;
import com.attendance.portal.web.ApiException;
import com.attendance.portal.web.SessionUser;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Authenticates Admin, Teacher, and Student users using BCrypt password hashes. */
@Service
public class AuthService {

    private final UserRepository users;
    private final StudentRepository students;
    private final PasswordEncoder encoder;

    public AuthService(UserRepository users, StudentRepository students, PasswordEncoder encoder) {
        this.users = users;
        this.students = students;
        this.encoder = encoder;
    }

    @Transactional(readOnly = true)
    public SessionUser authenticate(LoginRequest req) {
        String username = req == null || req.username() == null ? "" : req.username().trim();
        String password = req == null || req.password() == null ? "" : req.password();
        String roleInput = req == null || req.role() == null ? "" : req.role().trim().toUpperCase();

        if (username.isEmpty() || password.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter both username and password.");
        }

        Role requestedRole = null;
        if (!roleInput.isEmpty()) {
            try {
                requestedRole = Role.valueOf(roleInput);
            } catch (IllegalArgumentException e) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Choose Admin, Teacher, or Student.");
            }
        }

        User user = users.findByUsernameIgnoreCase(username)
                .filter(u -> encoder.matches(password, u.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid username or password."));

        if (requestedRole != null && user.getRole() != requestedRole) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid username, password, or role.");
        }

        String usn = null;
        if (user.getRole() == Role.STUDENT) {
            Student student = students.findByUsnIgnoreCase(user.getUsername())
                    .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Student profile not found."));
            usn = student.getUsn();
        }

        return new SessionUser(user.getId(), user.getFullName(), user.getRole().name(), usn);
    }
}
