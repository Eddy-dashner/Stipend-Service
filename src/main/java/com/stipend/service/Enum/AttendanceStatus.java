package com.stipend.service.Enum;

import com.fasterxml.jackson.annotation.JsonCreator;

/**
 * The attendance service's statuses, one to one. ABSENT and ABSENT_COMMUNICATED are kept
 * apart for reporting but count the same (see AttendanceRules).
 */
public enum AttendanceStatus {
    PRESENT,
    ABSENT,
    ABSENT_COMMUNICATED,
    LATE_PRESENT;

    public boolean isAbsence() {
        return this == ABSENT || this == ABSENT_COMMUNICATED;
    }

    /**
     * Reads a status name from an attendance event. The legacy name {@code LATE} maps to
     * {@link #LATE_PRESENT}; anything else unknown (including the retired EXCUSED and
     * APPROVED_HALF_DAY) is rejected so the event goes to the DLT.
     */
    @JsonCreator
    public static AttendanceStatus fromEventValue(String value) {
        if (value == null) {
            return null;
        }
        String name = value.trim().toUpperCase();
        if (name.equals("LATE")) {
            return LATE_PRESENT;
        }
        return valueOf(name);
    }
}
