package com.attendance.portal.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;

/** Server-side session and role enforcement helpers. */
public final class Auth {
    public static final String KEY = "user";

    private Auth() { }

    public static SessionUser current(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        Object u = (session == null) ? null : session.getAttribute(KEY);
        return (u instanceof SessionUser su) ? su : null;
    }

    public static SessionUser requireLogin(HttpServletRequest req) {
        SessionUser su = current(req);
        if (su == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Please log in.");
        }
        return su;
    }

    public static SessionUser requireAdmin(HttpServletRequest req) {
        SessionUser su = requireLogin(req);
        if (!"ADMIN".equals(su.role())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only admins can perform this action.");
        }
        return su;
    }

    public static SessionUser requireStaff(HttpServletRequest req) {
        SessionUser su = requireLogin(req);
        if (!"ADMIN".equals(su.role()) && !"TEACHER".equals(su.role())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only teachers or admins can perform this action.");
        }
        return su;
    }
}
