package com.attendance.portal.repo;

import com.attendance.portal.model.AttendanceRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface AttendanceRepository extends JpaRepository<AttendanceRecord, Long> {

    @Query("""
           select a from AttendanceRecord a
           join fetch a.student s
           where s.schoolClass.id = :classId
             and a.course.id = :courseId
             and a.date = :date
           """)
    List<AttendanceRecord> findForClassCourseDate(
            @Param("classId") Long classId,
            @Param("courseId") Long courseId,
            @Param("date") LocalDate date
    );

    @Query("""
           select a from AttendanceRecord a
           join fetch a.student s
           join fetch s.schoolClass c
           join fetch a.course cr
           left join fetch a.markedBy u
           where (:classId is null or c.id = :classId)
             and (:courseId is null or cr.id = :courseId)
             and (:studentId is null or s.id = :studentId)
             and (:fromDate is null or a.date >= :fromDate)
             and (:toDate is null or a.date <= :toDate)
           order by a.date desc, s.usn asc, cr.code asc
           """)
    List<AttendanceRecord> findFiltered(
            @Param("classId") Long classId,
            @Param("courseId") Long courseId,
            @Param("studentId") Long studentId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate
    );

    @Modifying
    @Query("delete from AttendanceRecord a where a.student.id = :studentId")
    void deleteByStudentId(@Param("studentId") Long studentId);

    @Modifying
    @Query("delete from AttendanceRecord a where a.course.id = :courseId")
    void deleteByCourseId(@Param("courseId") Long courseId);

    @Modifying
    @Query("update AttendanceRecord a set a.markedBy = null where a.markedBy.id = :userId")
    void clearMarkerByUserId(@Param("userId") Long userId);
}
