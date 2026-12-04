package com.attendance.portal;

import com.attendance.portal.service.AttendanceService;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@SuppressWarnings("null")
class AttendancePortalTests {

    @Autowired
    private MockMvc mvc;

    private final JsonMapper json = JsonMapper.builder().build();

    private MockHttpSession loginSession(String username, String password, String role) throws Exception {
        String body = json.writeValueAsString(java.util.Map.of(
                "username", username, "password", password, "role", role));
        MvcResult res = mvc.perform(post("/api/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value(role))
                .andReturn();
        MockHttpSession session = (MockHttpSession) res.getRequest().getSession(false);
        assertNotNull(session);
        return session;
    }

    @Test
    void segregatedFrontendAndHealthEndpointWork() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("index.html"));

        mvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Student Attendance Portal")));

        mvc.perform(get("/css/styles.css"))
                .andExpect(status().isOk());

        mvc.perform(get("/js/app.js"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.app").value("attendance-portal"))
                .andExpect(jsonPath("$.status").value("ok"));
    }

    @Test
    void attendancePercentageAndThresholdLogic() {
        assertEquals(0.0, AttendanceService.calculatePercentage(0, 0, 0));
        assertFalse(AttendanceService.isBelowThreshold(0, 0, 0));

        // Present + Late count as attended: (7 + 2) / 12 = 75.0% -> NOT below 75%
        assertEquals(75.0, AttendanceService.calculatePercentage(7, 2, 12));
        assertFalse(AttendanceService.isBelowThreshold(7, 2, 12));

        // 8 / 11 = 72.7% -> below 75%
        assertEquals(72.7, AttendanceService.calculatePercentage(6, 2, 11));
        assertTrue(AttendanceService.isBelowThreshold(6, 2, 11));
    }

    @Test
    void loginRolesAndAuthorization() throws Exception {
        mvc.perform(post("/api/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"wrong\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"teacher1\",\"password\":\"teacher123\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isUnauthorized());

        MockHttpSession stuSession = loginSession("1ST25AI013", "student123", "STUDENT");

        mvc.perform(get("/api/attendance/student/1ST25AI013").session(stuSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usn").value("1ST25AI013"))
                .andExpect(jsonPath("$.below75").value(true))
                .andExpect(jsonPath("$.subjects", hasSize(10)));

        mvc.perform(get("/api/attendance/student/1ST25AI001").session(stuSession))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/admin/teachers").session(stuSession))
                .andExpect(status().isForbidden());
    }

    @Test
    void teacherMarkEditDuplicatePreventAndCsvExport() throws Exception {
        MockHttpSession teacherSession = loginSession("teacher1", "teacher123", "TEACHER");

        String payload = """
                {
                  "classId": 1,
                  "courseId": 1,
                  "date": "2026-11-25",
                  "records": [
                    {"studentId": 1, "status": "PRESENT"},
                    {"studentId": 2, "status": "LATE"},
                    {"studentId": 3, "status": "ABSENT"}
                  ]
                }
                """;
        mvc.perform(post("/api/attendance").session(teacherSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(3));

        // Duplicate studentId in same request rejected
        String dupPayload = """
                {
                  "classId": 1,
                  "courseId": 1,
                  "date": "2026-11-25",
                  "records": [
                    {"studentId": 1, "status": "PRESENT"},
                    {"studentId": 1, "status": "ABSENT"}
                  ]
                }
                """;
        mvc.perform(post("/api/attendance").session(teacherSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(dupPayload))
                .andExpect(status().isBadRequest());

        // Load existing session for editing, then update student 3 to PRESENT
        mvc.perform(get("/api/attendance")
                        .param("classId", "1")
                        .param("courseId", "1")
                        .param("date", "2026-11-25")
                        .session(teacherSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyMarked").value(true))
                .andExpect(jsonPath("$.records[?(@.studentId==2)].status", contains("LATE")))
                .andExpect(jsonPath("$.records[?(@.studentId==3)].status", contains("ABSENT")));

        String editPayload = """
                {
                  "classId": 1,
                  "courseId": 1,
                  "date": "2026-11-25",
                  "records": [
                    {"studentId": 3, "status": "PRESENT"}
                  ]
                }
                """;
        mvc.perform(post("/api/attendance").session(teacherSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(editPayload))
                .andExpect(status().isOk());

        // Invalid date range rejected cleanly
        mvc.perform(get("/api/attendance/reports")
                        .param("from", "2026-11-26")
                        .param("to", "2026-11-25")
                        .session(teacherSession))
                .andExpect(status().isBadRequest());

        // Verify CSV export for date range 2026-11-25 to 2026-11-25
        mvc.perform(get("/api/attendance/reports/export")
                        .param("classId", "1")
                        .param("courseId", "1")
                        .param("from", "2026-11-25")
                        .param("to", "2026-11-25")
                        .session(teacherSession))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string(containsString("Date,USN,Student Name,Class,Course Code,Course Name,Status,Marked By")))
                .andExpect(content().string(containsString("\"LATE\"")));
    }

    @Test
    void adminCrudAndSafeCascadeDeletion() throws Exception {
        MockHttpSession adminSession = loginSession("admin", "admin123", "ADMIN");

        MvcResult clsRes = mvc.perform(post("/api/admin/classes").session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"AI - Sem 3 - C\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("AI - Sem 3 - C"))
                .andReturn();
        String clsId = json.readTree(clsRes.getResponse().getContentAsString()).get("id").asText();

        MvcResult crsRes = mvc.perform(post("/api/admin/courses").session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"BCS399\",\"name\":\"Cloud Lab\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("BCS399"))
                .andReturn();
        String crsId = json.readTree(crsRes.getResponse().getContentAsString()).get("id").asText();

        MvcResult tchRes = mvc.perform(post("/api/admin/teachers").session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"teacher9\",\"fullName\":\"Prof. Meera\",\"password\":\"pass123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String tchId = json.readTree(tchRes.getResponse().getContentAsString()).get("id").asText();
        MockHttpSession tchSession = loginSession("teacher9", "pass123", "TEACHER");

        MvcResult stuRes = mvc.perform(post("/api/admin/students").session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usn\":\"1ST25AI099\",\"name\":\"Test Student\",\"classId\":" + clsId + ",\"password\":\"secret9\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String stuId = json.readTree(stuRes.getResponse().getContentAsString()).get("id").asText();

        mvc.perform(put("/api/admin/students/" + stuId).session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usn\":\"1ST25AI099\",\"name\":\"Updated Student\",\"classId\":" + clsId + ",\"password\":\"\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated Student"));

        // Mark attendance by teacher9 for student 1ST25AI099 on BCS399, then verify deleting teacher & student succeeds
        mvc.perform(post("/api/attendance").session(tchSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"classId\":" + clsId + ",\"courseId\":" + crsId + ",\"date\":\"2026-11-24\",\"records\":[{\"studentId\":" + stuId + ",\"status\":\"PRESENT\"}]}"))
                .andExpect(status().isOk());

        mvc.perform(delete("/api/admin/teachers/" + tchId).session(adminSession)).andExpect(status().isOk());
        mvc.perform(get("/api/attendance/reports").param("studentId", stuId).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.records[0].markedBy").value("System"));

        // Deleting class while student is assigned should fail with 409 Conflict
        mvc.perform(delete("/api/admin/classes/" + clsId).session(adminSession)).andExpect(status().isConflict());

        // Delete student (with attendance records), course, and class
        mvc.perform(delete("/api/admin/students/" + stuId).session(adminSession)).andExpect(status().isOk());
        mvc.perform(delete("/api/admin/courses/" + crsId).session(adminSession)).andExpect(status().isOk());
        mvc.perform(delete("/api/admin/classes/" + clsId).session(adminSession)).andExpect(status().isOk());
    }
}
