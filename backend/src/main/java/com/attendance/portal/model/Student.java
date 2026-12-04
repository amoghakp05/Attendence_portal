package com.attendance.portal.model;

import jakarta.persistence.*;

/** Student profile linked to a class/section and a STUDENT login account. */
@Entity
@Table(name = "students")
public class Student {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String usn;

    @Column(nullable = false, length = 100)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false)
    private SchoolClass schoolClass;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    protected Student() { }

    public Student(String usn, String name, SchoolClass schoolClass, User user) {
        this.usn = usn;
        this.name = name;
        this.schoolClass = schoolClass;
        this.user = user;
    }

    public Long getId() { return id; }
    public String getUsn() { return usn; }
    public void setUsn(String usn) { this.usn = usn; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public SchoolClass getSchoolClass() { return schoolClass; }
    public void setSchoolClass(SchoolClass schoolClass) { this.schoolClass = schoolClass; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
}
