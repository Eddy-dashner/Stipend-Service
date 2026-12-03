package com.stipend.service.service;

import com.stipend.service.Event.StudentRegisteredEvent;
import com.stipend.service.Enum.StudentStatus;
import com.stipend.service.Model.StipendPolicy;
import com.stipend.service.Model.Student;
import com.stipend.service.Repository.AttendanceRecordRepository;
import com.stipend.service.Repository.StipendPolicyRepository;
import com.stipend.service.Repository.StudentRegistrationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
public class StudentRegistrationService {

    private final StudentRegistrationRepository studentRegistrationRepository;
    private final StipendPolicyRepository stipendPolicyRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final ZoneId cohortDateZone;

    public StudentRegistrationService(
            StudentRegistrationRepository studentRegistrationRepository,
            StipendPolicyRepository stipendPolicyRepository,
            AttendanceRecordRepository attendanceRecordRepository,
            @Value("${app.registration.business-time-zone:Africa/Kigali}")
            String businessTimeZone) {
        this.studentRegistrationRepository = studentRegistrationRepository;
        this.stipendPolicyRepository = stipendPolicyRepository;
        this.attendanceRecordRepository = attendanceRecordRepository;
        this.cohortDateZone = ZoneId.of(businessTimeZone);
    }

    @Transactional
    public void register(StudentRegisteredEvent event) {
        Student student = studentRegistrationRepository.findById(event.studentId())
                .orElseGet(() -> Student.builder()
                        .studentId(event.studentId())
                        .status(StudentStatus.ACTIVE)
                        .build());

        student.setStudentId(event.studentId());
        student.setFirstName(event.firstName());
        student.setLastName(event.lastName());
        student.setProgramId(event.programId());
        student.setCohortId(event.cohortId());
        LocalDate cohortStartDate = event.cohortStartDate()
                .atZone(cohortDateZone)
                .toLocalDate();
        ensureDefaultPolicy(event, cohortStartDate);
        student.setCohortStartDate(cohortStartDate);
        student.setCohortEndDate(
                event.cohortEndDate()
                        .atZone(cohortDateZone)
                        .toLocalDate()
        );
        student.setRegisteredAt(event.registeredAt());
        student.setRegistrationDate(event.registrationDate());
        student.setVersion(event.version());
        student.setUpdatedAt(Instant.now());

        student.setCohortStipendEligible(event.stipendEligible());
        student.setStipendEligible(
                student.getStatus() == StudentStatus.ACTIVE && event.stipendEligible()
        );
        student.setStipendBaseAmount(event.monthlyStipendAmount());
        student.setStipendCurrency(event.stipendCurrency());

        if (event.enrolledOn() != null) {
            student.setEnrolledOn(event.enrolledOn());
        } else if (student.getEnrolledOn() == null && event.registrationDate() != null) {
            student.setEnrolledOn(event.registrationDate().atZone(cohortDateZone).toLocalDate());
        }
        if (event.leftOn() != null) {
            student.setLeftOn(event.leftOn());
        }
        if (event.groupId() != null) {
            student.setGroupId(event.groupId());
            student.setGroupName(event.groupName());
            student.setTrackId(event.trackId());
            student.setTrackName(event.trackName());
        }

        studentRegistrationRepository.save(student);
        if (event.groupId() != null) {
            // Records received before groups existed belong to the student's group.
            attendanceRecordRepository.assignGroupToUngroupedRecords(
                    event.studentId(), event.groupId(), event.trackId());
        }
    }

    private void ensureDefaultPolicy(StudentRegisteredEvent event, LocalDate effectiveFrom) {
        if (stipendPolicyRepository.existsByCohortId(event.cohortId())) {
            return;
        }

        StipendPolicy policy = StipendPolicy.builder()
                .programId(event.programId())
                .cohortId(event.cohortId())
                .enabled(true)
                .effectiveFrom(effectiveFrom)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
        // Pay is base minus effective absences x daily value; tiers no longer apply.
        policy.validate();
        stipendPolicyRepository.save(policy);
    }
}
