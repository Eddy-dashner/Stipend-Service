package com.stipend.service.Repository;

import com.stipend.service.Enum.StudentStatus;
import com.stipend.service.Model.Student;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StudentRegistrationRepository extends JpaRepository<Student, UUID> {
    List<Student> findByStatusAndStipendEligibleTrue(StudentStatus status);

    /**
     * Students to pay for a month: active and eligible, or dropped out on or after the
     * first day of the month (paid, prorated, up to their drop date).
     */
    @Query("""
            select student from Student student
            where (student.status = :active and student.stipendEligible = true)
               or (student.status = :droppedOut and student.cohortStipendEligible = true
                   and student.leftOn is not null and student.leftOn >= :periodStart)
            """)
    List<Student> findStipendCandidates(
            @Param("periodStart") LocalDate periodStart,
            @Param("active") StudentStatus active,
            @Param("droppedOut") StudentStatus droppedOut
    );

    @Query("select min(student.cohortStartDate) from Student student")
    Optional<LocalDate> findEarliestCohortStartDate();
}
