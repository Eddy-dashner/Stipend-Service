package com.stipend.service.attendance;

import com.stipend.service.Enum.AttendanceStatus;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * THE attendance rules, shared by the attendance app and the stipend service. The
 * attendance service holds an identical copy of this class (same name, same logic, same
 * test cases), so a student's score in the app always matches their pay.
 * <ul>
 *   <li>PRESENT: full credit.</li>
 *   <li>ABSENT and ABSENT_COMMUNICATED: identical, the day earns nothing.</li>
 *   <li>No record on a day the student's group met (an unmarked day) = ABSENT.</li>
 *   <li>LATE_PRESENT: every 3 lates = 1 absence; 1 or 2 lates cost nothing.</li>
 *   <li>Effective absences = absences + unmarked days + floor(lates / 3).</li>
 * </ul>
 * Lates are counted per calendar month: callers tally one month at a time.
 */
public final class AttendanceRules {

    public static final int LATES_PER_ABSENCE = 3;

    private AttendanceRules() {
    }

    public static int effectiveAbsences(int absent, int absentCommunicated, int unmarked, int lates) {
        if (absent < 0 || absentCommunicated < 0 || unmarked < 0 || lates < 0) {
            throw new IllegalArgumentException("Attendance counts cannot be negative");
        }
        return absent + absentCommunicated + unmarked + lates / LATES_PER_ABSENCE;
    }

    /**
     * Tallies one period (normally one month) for one student.
     *
     * @param classDays days the student's group met, already limited to the student's enrolment
     * @param records   the student's status per day, limited to the same window; a day with a
     *                  record is always a class day
     */
    public static Tally tally(Collection<LocalDate> classDays, Map<LocalDate, AttendanceStatus> records) {
        SortedSet<LocalDate> days = new TreeSet<>(classDays);
        days.addAll(records.keySet());

        int present = 0, late = 0, absent = 0, communicated = 0;
        List<LocalDate> unmarked = new ArrayList<>();
        for (LocalDate day : days) {
            AttendanceStatus status = records.get(day);
            if (status == null) {
                unmarked.add(day);
                continue;
            }
            switch (status) {
                case PRESENT -> present++;
                case LATE_PRESENT -> late++;
                case ABSENT -> absent++;
                case ABSENT_COMMUNICATED -> communicated++;
            }
        }
        return new Tally(days.size(), present, late, absent, communicated, List.copyOf(unmarked));
    }

    public record Tally(
            int classDays,
            int present,
            int late,
            int absent,
            int absentCommunicated,
            List<LocalDate> unmarkedDates
    ) {
        public int unmarked() {
            return unmarkedDates.size();
        }

        public int effectiveAbsences() {
            return AttendanceRules.effectiveAbsences(absent, absentCommunicated, unmarked(), late);
        }

        /** Days the student is credited for: class days minus effective absences. */
        public int creditedDays() {
            return classDays - effectiveAbsences();
        }

        /** 100% when no class was held. */
        public double percentage() {
            return classDays == 0 ? 100.0 : creditedDays() * 100.0 / classDays;
        }
    }
}
