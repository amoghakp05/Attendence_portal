package com.attendance.portal.model;

import jakarta.persistence.*;

/** Represents a class or section (e.g., "AI - Sem 3 - A"). */
@Entity
@Table(name = "classes")
public class SchoolClass {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 80)
    private String name;

    protected SchoolClass() { }

    public SchoolClass(String name) {
        this.name = name;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
}
