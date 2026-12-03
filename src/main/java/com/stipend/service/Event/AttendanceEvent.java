package com.stipend.service.Event;

import com.stipend.service.Enum.AttendanceStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * An attendance record from the attendance service. version is the record's revision
 * (higher = newer). groupId, trackId, sessionId and sessionTrainerName are sent by the
 * attendance service since groups were introduced; older events have them null.
 */
public record AttendanceEvent(
        UUID eventId,
        UUID attendanceId,
        UUID studentId,
        UUID programId,
        UUID cohortId,
        AttendanceStatus attendanceStatus,
        LocalDate attendanceDate,
        Instant timestamp,
        int version,
        UUID groupId,
        UUID trackId,
        UUID sessionId,
        String sessionTrainerName
) {
    /** An event without group information (sent before groups existed). */
    public AttendanceEvent(UUID eventId, UUID attendanceId, UUID studentId, UUID programId, UUID cohortId,
                           AttendanceStatus attendanceStatus, LocalDate attendanceDate, Instant timestamp,
                           int version) {
        this(eventId, attendanceId, studentId, programId, cohortId, attendanceStatus, attendanceDate, timestamp,
                version, null, null, null, null);
    }
}
