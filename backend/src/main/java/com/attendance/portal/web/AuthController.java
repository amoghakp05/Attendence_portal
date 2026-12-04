package com.attendance.portal.web;

import com.attendance.portal.dto.Dto.LoginRequest;
import com.attendance.portal.dto.Dto.LoginResponse;
import com.attendance.portal.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Session-based login, logout, and current-user endpoints. */
@RestController
@RequestMapping("/api")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public LoginResponse login(@RequestBody LoginRequest body, HttpServletRequest req) {
        SessionUser user = authService.authenticate(body);
        HttpSession old = req.getSession(false);
        if (old != null) old.invalidate();
        req.getSession(true).setAttribute(Auth.KEY, user);
        return toResponse(user);
    }

    @PostMapping("/logout")
    public Map<String, String> logout(HttpServletRequest req) {
        HttpSession s = req.getSession(false);
        if (s != null) s.invalidate();
        return Map.of("status", "ok");
    }

    @GetMapping("/me")
    public LoginResponse me(HttpServletRequest req) {
        return toResponse(Auth.requireLogin(req));
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("app", "attendance-portal", "status", "ok");
    }

    private static LoginResponse toResponse(SessionUser u) {
        return new LoginResponse(u.userId(), u.name(), u.role(), u.usn());
    }
}
