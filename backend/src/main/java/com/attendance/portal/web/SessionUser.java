package com.attendance.portal.web;

import java.io.Serializable;

/** Logged-in user details stored in the server-side HTTP session. */
public record SessionUser(Long userId, String name, String role, String usn) implements Serializable { }
