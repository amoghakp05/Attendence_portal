package com.attendance.portal.service;

import com.attendance.portal.dto.Dto.*;
import com.attendance.portal.model.*;
import com.attendance.portal.repo.*;
import com.attendance.portal.web.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.regex.Pattern;

/** Admin CRUD operations for classes, courses, teachers, and students. */
@Service
public class AdminService {

    private static final Pattern USN_FORMAT = Pattern.compile("^[A-Z0-9]{5,20}$");
    private static final Pattern USERNAME_FORMAT = Pattern.compile("^[a-zA-Z0-9._-]{3,50}$");
    private static final Pattern CODE_FORMAT = Pattern.compile("^[A-Z0-9_-]{2,30}$");
    private static final Pattern NAME_FORMAT = Pattern.compile("^[\\p{L}0-9 .,'&()/\\-]{1,100}$");

    private final SchoolClassRepository classes;
    private final CourseRepository courses;
    private final UserRepository users;
    private final StudentRepository students;
    private final AttendanceRepository attendance;
    private final PasswordEncoder encoder;

    @Value("${app.student.default-password:student123}")
    private String defaultStudentPassword;

    public AdminService(SchoolClassRepository classes, CourseRepository courses,
                        UserRepository users, StudentRepository students,
                        AttendanceRepository attendance, PasswordEncoder encoder) {
        this.classes = classes;
        this.courses = courses;
        this.users = users;
        this.students = students;
        this.attendance = attendance;
        this.encoder = encoder;
    }

    // ---------- Classes / Sections ----------

    @Transactional(readOnly = true)
    public List<ClassDto> listClasses() {
        return classes.findAllByOrderByNameAsc().stream()
                .map(c -> new ClassDto(c.getId(), c.getName()))
                .toList();
    }

    @Transactional
    public ClassDto createClass(ClassDto body) {
        String name = normalizeText(body == null ? null : body.name());
        validateName(name, "Class/section name");
        if (classes.findByNameIgnoreCase(name).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "A class with this name already exists.");
        }
        SchoolClass saved = classes.save(new SchoolClass(name));
        return new ClassDto(saved.getId(), saved.getName());
    }

    @Transactional
    public ClassDto updateClass(Long id, ClassDto body) {
        SchoolClass existing = classes.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Class not found."));
        String name = normalizeText(body == null ? null : body.name());
        validateName(name, "Class/section name");
        classes.findByNameIgnoreCase(name)
                .filter(other -> !other.getId().equals(id))
                .ifPresent(x -> { throw new ApiException(HttpStatus.CONFLICT, "A class with this name already exists."); });
        existing.setName(name);
        return new ClassDto(existing.getId(), existing.getName());
    }

    @Transactional
    public void deleteClass(Long id) {
        SchoolClass existing = classes.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Class not found."));
        if (students.countBySchoolClass_Id(id) > 0) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Cannot delete class while students are assigned to it. Reassign or remove its students first.");
        }
        classes.delete(existing);
    }

    // ---------- Courses / Subjects ----------

    @Transactional(readOnly = true)
    public List<CourseDto> listCourses() {
        return courses.findAllByOrderByCodeAsc().stream()
                .map(c -> new CourseDto(c.getId(), c.getCode(), c.getName()))
                .toList();
    }

    @Transactional
    public CourseDto createCourse(CourseDto body) {
        String code = normalizeCode(body == null ? null : body.code());
        String name = normalizeText(body == null ? null : body.name());
        validateCourse(code, name);
        if (courses.findByCodeIgnoreCase(code).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "A course with this code already exists.");
        }
        Course saved = courses.save(new Course(code, name));
        return new CourseDto(saved.getId(), saved.getCode(), saved.getName());
    }

    @Transactional
    public CourseDto updateCourse(Long id, CourseDto body) {
        Course existing = courses.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Course not found."));
        String code = normalizeCode(body == null ? null : body.code());
        String name = normalizeText(body == null ? null : body.name());
        validateCourse(code, name);
        courses.findByCodeIgnoreCase(code)
                .filter(other -> !other.getId().equals(id))
                .ifPresent(x -> { throw new ApiException(HttpStatus.CONFLICT, "A course with this code already exists."); });
        existing.setCode(code);
        existing.setName(name);
        return new CourseDto(existing.getId(), existing.getCode(), existing.getName());
    }

    @Transactional
    public void deleteCourse(Long id) {
        Course existing = courses.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Course not found."));
        attendance.deleteByCourseId(id);
        courses.delete(existing);
    }

    // ---------- Teachers ----------

    @Transactional(readOnly = true)
    public List<TeacherDto> listTeachers() {
        return users.findByRoleOrderByFullNameAsc(Role.TEACHER).stream()
                .map(u -> new TeacherDto(u.getId(), u.getUsername(), u.getFullName()))
                .toList();
    }

    @Transactional
    public TeacherDto createTeacher(TeacherSaveRequest body) {
        String username = body == null || body.username() == null ? "" : body.username().trim().toLowerCase();
        String fullName = normalizeText(body == null ? null : body.fullName());
        String password = body == null || body.password() == null ? "" : body.password();

        validateTeacherFields(username, fullName);
        if (password.length() < 6) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Teacher password must be at least 6 characters.");
        }
        if (users.findByUsernameIgnoreCase(username).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Username is already in use.");
        }
        User saved = users.save(new User(username, encoder.encode(password), fullName, Role.TEACHER));
        return new TeacherDto(saved.getId(), saved.getUsername(), saved.getFullName());
    }

    @Transactional
    public TeacherDto updateTeacher(Long id, TeacherSaveRequest body) {
        User existing = users.findById(id)
                .filter(u -> u.getRole() == Role.TEACHER)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Teacher not found."));

        String username = body == null || body.username() == null ? "" : body.username().trim().toLowerCase();
        String fullName = normalizeText(body == null ? null : body.fullName());
        String password = body == null || body.password() == null ? "" : body.password();

        validateTeacherFields(username, fullName);
        users.findByUsernameIgnoreCase(username)
                .filter(other -> !other.getId().equals(id))
                .ifPresent(x -> { throw new ApiException(HttpStatus.CONFLICT, "Username is already in use."); });

        existing.setUsername(username);
        existing.setFullName(fullName);
        if (!password.isBlank()) {
            if (password.length() < 6) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Password must be at least 6 characters.");
            }
            existing.setPasswordHash(encoder.encode(password));
        }
        return new TeacherDto(existing.getId(), existing.getUsername(), existing.getFullName());
    }

    @Transactional
    public void deleteTeacher(Long id) {
        User existing = users.findById(id)
                .filter(u -> u.getRole() == Role.TEACHER)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Teacher not found."));
        attendance.clearMarkerByUserId(id);
        users.delete(existing);
    }

    // ---------- Students ----------

    @Transactional(readOnly = true)
    public List<StudentDto> listStudents(Long classId) {
        List<Student> list = (classId == null)
                ? students.findAllWithClassOrderByUsnAsc()
                : students.findByClassIdOrderByUsnAsc(classId);
        return list.stream().map(AdminService::toStudentDto).toList();
    }

    @Transactional
    public StudentDto createStudent(StudentSaveRequest body) {
        String usn = normalizeCode(body == null ? null : body.usn());
        String name = normalizeText(body == null ? null : body.name());
        Long classId = body == null ? null : body.classId();
        String rawPassword = body == null || body.password() == null ? "" : body.password();

        validateStudentFields(usn, name, classId);
        String password = rawPassword.isBlank() ? defaultStudentPassword : rawPassword;
        if (password.length() < 6) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Student password must be at least 6 characters.");
        }
        if (students.findByUsnIgnoreCase(usn).isPresent() || users.findByUsernameIgnoreCase(usn).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "A student or user with this USN already exists.");
        }

        SchoolClass schoolClass = classes.findById(classId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Selected class does not exist."));
        User user = users.save(new User(usn, encoder.encode(password), name, Role.STUDENT));
        Student saved = students.save(new Student(usn, name, schoolClass, user));
        return toStudentDto(saved);
    }

    @Transactional
    public StudentDto updateStudent(Long id, StudentSaveRequest body) {
        Student existing = students.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Student not found."));

        String usn = normalizeCode(body == null ? null : body.usn());
        String name = normalizeText(body == null ? null : body.name());
        Long classId = body == null ? null : body.classId();
        String rawPassword = body == null || body.password() == null ? "" : body.password();

        validateStudentFields(usn, name, classId);

        students.findByUsnIgnoreCase(usn)
                .filter(other -> !other.getId().equals(id))
                .ifPresent(x -> { throw new ApiException(HttpStatus.CONFLICT, "A student with this USN already exists."); });

        User linkedUser = existing.getUser();
        users.findByUsernameIgnoreCase(usn)
                .filter(other -> !other.getId().equals(linkedUser.getId()))
                .ifPresent(x -> { throw new ApiException(HttpStatus.CONFLICT, "Username/USN is already in use."); });

        SchoolClass schoolClass = classes.findById(classId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Selected class does not exist."));

        existing.setUsn(usn);
        existing.setName(name);
        existing.setSchoolClass(schoolClass);

        linkedUser.setUsername(usn);
        linkedUser.setFullName(name);
        if (!rawPassword.isBlank()) {
            if (rawPassword.length() < 6) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Password must be at least 6 characters.");
            }
            linkedUser.setPasswordHash(encoder.encode(rawPassword));
        }

        return toStudentDto(existing);
    }

    @Transactional
    public void deleteStudent(Long id) {
        Student existing = students.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Student not found."));
        User user = existing.getUser();
        attendance.deleteByStudentId(id);
        students.delete(existing);
        if (user != null) {
            users.delete(user);
        }
    }

    // ---------- Helpers ----------

    private static StudentDto toStudentDto(Student s) {
        return new StudentDto(s.getId(), s.getUsn(), s.getName(),
                s.getSchoolClass().getId(), s.getSchoolClass().getName());
    }

    private static String normalizeText(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ");
    }

    private static String normalizeCode(String s) {
        return s == null ? "" : s.trim().toUpperCase();
    }

    private static void validateName(String name, String label) {
        if (name.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, label + " is required.");
        }
        if (!NAME_FORMAT.matcher(name).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, label + " contains unsupported characters.");
        }
    }

    private static void validateCourse(String code, String name) {
        if (code.isEmpty() || name.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter both course code and course name.");
        }
        if (!CODE_FORMAT.matcher(code).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Course code should be 2-30 letters, digits, '-' or '_'.");
        }
        validateName(name, "Course name");
    }

    private static void validateTeacherFields(String username, String fullName) {
        if (username.isEmpty() || fullName.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter both username and full name.");
        }
        if (!USERNAME_FORMAT.matcher(username).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Username must be 3-50 letters, digits, '.', '_' or '-'.");
        }
        validateName(fullName, "Full name");
    }

    private static void validateStudentFields(String usn, String name, Long classId) {
        if (usn.isEmpty() || name.isEmpty() || classId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter USN, student name, and class.");
        }
        if (!USN_FORMAT.matcher(usn).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "USN should be 5-20 letters and digits, e.g. 1ST25AI054.");
        }
        validateName(name, "Student name");
    }
}
