package com.stipend.service.Event;

import com.stipend.service.Enum.StudentStatus;

import java.time.LocalDate;
import java.util.UUID;

/** effectiveDate: the last day of enrolment for DROPPED_OUT (null in older events). */
public record StudentStatusChangedEvent(
        UUID eventId,
        UUID studentId,
        StudentStatus status,
        int version,
        LocalDate effectiveDate
) {
    public StudentStatusChangedEvent(UUID eventId, UUID studentId, StudentStatus status, int version) {
        this(eventId, studentId, status, version, null);
    }
}
