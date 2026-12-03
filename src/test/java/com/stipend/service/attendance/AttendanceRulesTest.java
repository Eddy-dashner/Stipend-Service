package com.stipend.service.attendance;

import com.stipend.service.Enum.AttendanceStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The shared rule set. The stipend service runs the SAME cases against its copy of
 * AttendanceRules (stipend-service: AttendanceRulesTest), so the two never drift apart.
 */
class AttendanceRulesTest {

    @ParameterizedTest(name = "absent={0} communicated={1} unmarked={2} lates={3} -> {4}")
    @CsvSource({
            // absent, absentCommunicated, unmarked, lates, effectiveAbsences
            "0, 0, 0, 0, 0",
            "0, 0, 0, 1, 0",
            "0, 0, 0, 2, 0",   // 2 lates -> no deduction
            "0, 0, 0, 3, 1",   // 3 lates -> 1 day
            "0, 0, 0, 5, 1",
            "0, 0, 0, 6, 2",
            "1, 0, 0, 0, 1",
            "0, 1, 0, 0, 1",   // absence with notice = absence
            "0, 0, 1, 0, 1",   // unmarked = absence
            "2, 1, 1, 4, 5",
    })
    void effectiveAbsences(int absent, int communicated, int unmarked, int lates, int expected) {
        assertEquals(expected, AttendanceRules.effectiveAbsences(absent, communicated, unmarked, lates));
    }

    @Test
    void negativeCountsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> AttendanceRules.effectiveAbsences(-1, 0, 0, 0));
    }

    @Test
    void tallyTreatsDaysWithoutRecordAsUnmarkedAndRecordsAsClassDays() {
        LocalDate d1 = LocalDate.of(2026, 3, 2), d2 = d1.plusDays(1), d3 = d1.plusDays(2), d4 = d1.plusDays(3);
        // d4 is not in the group's days but the student has a record: still a class day.
        AttendanceRules.Tally tally = AttendanceRules.tally(List.of(d1, d2, d3),
                Map.of(d1, AttendanceStatus.PRESENT, d3, AttendanceStatus.LATE_PRESENT, d4, AttendanceStatus.ABSENT_COMMUNICATED));

        assertEquals(4, tally.classDays());
        assertEquals(List.of(d2), tally.unmarkedDates());
        assertEquals(2, tally.effectiveAbsences());
        assertEquals(2, tally.creditedDays());
        assertEquals(50.0, tally.percentage());
    }
}
