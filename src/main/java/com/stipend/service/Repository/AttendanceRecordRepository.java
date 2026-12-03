package com.stipend.service.Repository;

import com.stipend.service.Enum.AttendanceStatus;
import com.stipend.service.Model.AttendanceRecord;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select attendance from AttendanceRecord attendance "
            + "where attendance.attendanceId = :attendanceId")
    Optional<AttendanceRecord> findByIdForUpdate(
            @Param("attendanceId") UUID attendanceId
    );

    @Query("""
            select distinct attendance.date
            from AttendanceRecord attendance
            where attendance.cohortId = :cohortId
              and attendance.date between :startDate and :endDate
            order by attendance.date
            """)
    List<LocalDate> findDistinctAttendanceDatesByCohortIdAndDateBetween(
            @Param("cohortId") UUID cohortId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    /** Class days of a group: dates on which anyone in the group has a record. */
    @Query("""
            select distinct attendance.date
            from AttendanceRecord attendance
            where attendance.groupId = :groupId
              and attendance.date between :startDate and :endDate
            order by attendance.date
            """)
    List<LocalDate> findDistinctAttendanceDatesByGroupIdAndDateBetween(
            @Param("groupId") UUID groupId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    /** (date, trainer) of each class day of a group: who took the register that day. */
    @Query("""
            select attendance.date, max(attendance.sessionTrainerName)
            from AttendanceRecord attendance
            where attendance.groupId = :groupId
              and attendance.date between :startDate and :endDate
            group by attendance.date
            """)
    List<Object[]> findTrainersByGroupIdAndDateBetween(
            @Param("groupId") UUID groupId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    @Query("""
            select attendance.date, max(attendance.sessionTrainerName)
            from AttendanceRecord attendance
            where attendance.cohortId = :cohortId
              and attendance.date between :startDate and :endDate
            group by attendance.date
            """)
    List<Object[]> findTrainersByCohortIdAndDateBetween(
            @Param("cohortId") UUID cohortId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    /** Gives records received before groups existed the student's group and track. */
    @Modifying
    @Query("""
            update AttendanceRecord attendance
            set attendance.groupId = :groupId, attendance.trackId = :trackId
            where attendance.studentId = :studentId and attendance.groupId is null
            """)
    int assignGroupToUngroupedRecords(
            @Param("studentId") UUID studentId,
            @Param("groupId") UUID groupId,
            @Param("trackId") UUID trackId
    );

    List<AttendanceRecord> findByStudentIdAndCohortIdAndDateBetween(
            UUID studentId,
            UUID cohortId,
            LocalDate startDate,
            LocalDate endDate
    );

    @Query("""
            select min(attendance.date)
            from AttendanceRecord attendance
            where attendance.studentId = :studentId
              and attendance.cohortId = :cohortId
              and attendance.date between :startDate and :endDate
              and attendance.status = :status
            """)
    Optional<LocalDate> findFirstAttendanceDateByStudentIdAndCohortIdAndStatusAndDateBetween(
            @Param("studentId") UUID studentId,
            @Param("cohortId") UUID cohortId,
            @Param("status") AttendanceStatus status,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    @Query("""
            select count(distinct attendance.date)
            from AttendanceRecord attendance
            where attendance.studentId = :studentId
              and attendance.cohortId = :cohortId
              and attendance.date between :startDate and :endDate
              and attendance.status = :status
            """)
    long countDistinctAttendanceDatesByStudentIdAndCohortIdAndStatusAndDateBetween(
            @Param("studentId") UUID studentId,
            @Param("cohortId") UUID cohortId,
            @Param("status") AttendanceStatus status,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    @Query("""
            select count(distinct attendance.date)
            from AttendanceRecord attendance
            where attendance.studentId = :studentId
              and attendance.cohortId = :cohortId
              and attendance.date between :startDate and :endDate
              and attendance.status in :statuses
            """)
    long countDistinctAttendanceDatesByStudentIdAndCohortIdAndDateBetweenAndStatusIn(
            @Param("studentId") UUID studentId,
            @Param("cohortId") UUID cohortId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("statuses") Collection<AttendanceStatus> statuses
    );
}
