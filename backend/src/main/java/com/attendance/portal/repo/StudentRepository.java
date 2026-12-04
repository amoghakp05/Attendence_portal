package com.attendance.portal.repo;

import com.attendance.portal.model.Student;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StudentRepository extends JpaRepository<Student, Long> {

    @Query("select s from Student s join fetch s.schoolClass join fetch s.user where upper(s.usn) = upper(:usn)")
    Optional<Student> findByUsnIgnoreCase(@Param("usn") String usn);

    @Query("select s from Student s join fetch s.schoolClass order by s.usn asc")
    List<Student> findAllWithClassOrderByUsnAsc();

    @Query("select s from Student s join fetch s.schoolClass c where c.id = :classId order by s.usn asc")
    List<Student> findByClassIdOrderByUsnAsc(@Param("classId") Long classId);

    long countBySchoolClass_Id(Long classId);
}
