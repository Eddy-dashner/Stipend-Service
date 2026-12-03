package com.stipend.service.StipendRecords;

import com.stipend.service.Enum.AttendanceStatus;
import com.stipend.service.Enum.StipendRunIssueType;
import com.stipend.service.Enum.StipendStatus;
import com.stipend.service.Enum.StudentStatus;
import com.stipend.service.Model.AttendanceRecord;
import com.stipend.service.Model.MonthlyStipend;
import com.stipend.service.Model.StipendPolicy;
import com.stipend.service.Model.StipendRunIssue;
import com.stipend.service.Model.Student;
import com.stipend.service.Repository.AttendanceRecordRepository;
import com.stipend.service.Repository.MonthlyStipendRepository;
import com.stipend.service.Repository.StipendPolicyRepository;
import com.stipend.service.Repository.StipendRunIssueRepository;
import com.stipend.service.Repository.StudentRegistrationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Absence-based stipend: base - effective absences x daily value, with class days per group
 * and only the student's enrolment counted. Attendance records live in an in-memory list
 * that the repository mocks query.
 */
@ExtendWith(MockitoExtension.class)
class MonthlyStipendServiceTest {

    private static final YearMonth PERIOD = YearMonth.of(2026, 5);
    private static final LocalDate PERIOD_START = PERIOD.atDay(1);
    private static final LocalDate PERIOD_END = PERIOD.atEndOfMonth();
    private static final BigDecimal BASE = new BigDecimal("50000.00");
    /** Group A meets on 20 days: May 1-20. Daily value 50000 / 20 = 2500. */
    private static final List<LocalDate> GROUP_A_DAYS = days(1, 20);
    /** Group B meets on 10 different days: May 21-30. */
    private static final List<LocalDate> GROUP_B_DAYS = days(21, 30);

    @Mock private StudentRegistrationRepository studentRepository;
    @Mock private AttendanceRecordRepository attendanceRepository;
    @Mock private MonthlyStipendRepository stipendRepository;
    @Mock private StipendPolicyRepository policyRepository;
    @Mock private StipendRunIssueRepository issueRepository;

    private MonthlyStipendService service;
    private final UUID cohortId = UUID.randomUUID();
    private final UUID groupA = UUID.randomUUID();
    private final UUID groupB = UUID.randomUUID();
    private final List<Student> students = new ArrayList<>();
    private final List<AttendanceRecord> records = new ArrayList<>();
    private final Map<UUID, MonthlyStipend> existing = new HashMap<>();

    @BeforeEach
    void setUp() {
        service = new MonthlyStipendService(studentRepository, attendanceRepository, stipendRepository,
                policyRepository, issueRepository, "Africa/Kigali");

        lenient().when(studentRepository.findStipendCandidates(PERIOD_START, StudentStatus.ACTIVE, StudentStatus.DROPPED_OUT))
                .thenAnswer(inv -> List.copyOf(students));
        lenient().when(policyRepository.findEffectivePolicyForCohort(any(), any()))
                .thenAnswer(inv -> Optional.of(policy(inv.getArgument(0))));
        lenient().when(attendanceRepository.findByStudentIdAndCohortIdAndDateBetween(any(), any(), any(), any()))
                .thenAnswer(inv -> records.stream()
                        .filter(r -> r.getStudentId().equals(inv.getArgument(0)))
                        .filter(r -> r.getCohortId().equals(inv.getArgument(1)))
                        .filter(r -> inPeriod(r.getDate()))
                        .toList());
        lenient().when(attendanceRepository.findDistinctAttendanceDatesByGroupIdAndDateBetween(any(), any(), any()))
                .thenAnswer(inv -> records.stream()
                        .filter(r -> inv.getArgument(0).equals(r.getGroupId()) && inPeriod(r.getDate()))
                        .map(AttendanceRecord::getDate).distinct().sorted().toList());
        lenient().when(attendanceRepository.findDistinctAttendanceDatesByCohortIdAndDateBetween(any(), any(), any()))
                .thenAnswer(inv -> records.stream()
                        .filter(r -> inv.getArgument(0).equals(r.getCohortId()) && inPeriod(r.getDate()))
                        .map(AttendanceRecord::getDate).distinct().sorted().toList());
        lenient().when(attendanceRepository.findTrainersByGroupIdAndDateBetween(any(), any(), any()))
                .thenAnswer(inv -> records.stream()
                        .filter(r -> inv.getArgument(0).equals(r.getGroupId()))
                        .map(r -> new Object[]{r.getDate(), r.getSessionTrainerName()})
                        .toList());
        lenient().when(stipendRepository.findByStudentIdAndStipendYearAndStipendMonth(any(), anyInt(), anyInt()))
                .thenAnswer(inv -> Optional.ofNullable(existing.get(inv.<UUID>getArgument(0))));
        lenient().when(stipendRepository.save(any(MonthlyStipend.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    // ---- lates -----------------------------------------------------------------------

    @Test
    void twoLatesCostNothing() {
        Student student = student(groupA);
        attend(student, GROUP_A_DAYS, AttendanceStatus.PRESENT);
        mark(student, AttendanceStatus.LATE_PRESENT, 1, 2);

        MonthlyStipend stipend = calculateOne();

        assertThat(stipend.getLateDays()).isEqualTo(2);
        assertThat(stipend.getAbsenceCount()).isEqualByComparingTo("0");
        assertThat(stipend.getCalculatedAmount()).isEqualByComparingTo("50000.00");
    }

    @Test
    void threeLatesCostOneDay() {
        Student student = student(groupA);
        attend(student, GROUP_A_DAYS, AttendanceStatus.PRESENT);
        mark(student, AttendanceStatus.LATE_PRESENT, 1, 2, 3);

        MonthlyStipend stipend = calculateOne();

        assertThat(stipend.getAbsenceCount()).isEqualByComparingTo("1");
        assertThat(stipend.getDailyValue()).isEqualByComparingTo("2500");
        assertThat(stipend.getCalculatedAmount()).isEqualByComparingTo("47500.00");
        assertThat(stipend.getAttendancePercentage()).isEqualByComparingTo("95");
    }

    // ---- absences --------------------------------------------------------------------

    @Test
    void absenceWithNoticeCostsTheSameAsAbsence() {
        Student withNotice = student(groupA);
        Student without = student(groupA);
        attend(withNotice, GROUP_A_DAYS, AttendanceStatus.PRESENT);
        attend(without, GROUP_A_DAYS, AttendanceStatus.PRESENT);
        mark(withNotice, AttendanceStatus.ABSENT_COMMUNICATED, 5);
        mark(without, AttendanceStatus.ABSENT, 5);

        Map<UUID, MonthlyStipend> result = calculateAll();

        assertThat(result.get(withNotice.getStudentId()).getCalculatedAmount()).isEqualByComparingTo("47500.00");
        assertThat(result.get(without.getStudentId()).getCalculatedAmount()).isEqualByComparingTo("47500.00");
        assertThat(result.get(withNotice.getStudentId()).getAbsenceCount()).isEqualByComparingTo("1");
    }

    // ---- groups ----------------------------------------------------------------------

    @Test
    void groupAStudentLosesNothingOnGroupBDays() {
        Student a = student(groupA);
        Student b = student(groupB);
        attend(a, GROUP_A_DAYS, AttendanceStatus.PRESENT);
        attend(b, GROUP_B_DAYS, AttendanceStatus.PRESENT);

        Map<UUID, MonthlyStipend> result = calculateAll();

        MonthlyStipend stipendA = result.get(a.getStudentId());
        assertThat(stipendA.getScheduledTrainingDays()).isEqualTo(20);
        assertThat(stipendA.getAbsenceCount()).isEqualByComparingTo("0");
        assertThat(stipendA.getUnmarkedDays()).isZero();
        assertThat(stipendA.getCalculatedAmount()).isEqualByComparingTo("50000.00");
        assertThat(stipendA.getGroupId()).isEqualTo(groupA);

        MonthlyStipend stipendB = result.get(b.getStudentId());
        assertThat(stipendB.getScheduledTrainingDays()).isEqualTo(10);
        assertThat(stipendB.getDailyValue()).isEqualByComparingTo("5000");
        assertThat(stipendB.getCalculatedAmount()).isEqualByComparingTo("50000.00");
    }

    @Test
    void cohortWithoutGroupsWorksAsOneDefaultGroup() {
        UUID defaultGroup = UUID.randomUUID();
        Student first = student(defaultGroup);
        Student second = student(defaultGroup);
        attend(first, GROUP_A_DAYS, AttendanceStatus.PRESENT);
        attend(second, GROUP_A_DAYS, AttendanceStatus.PRESENT);
        mark(second, AttendanceStatus.ABSENT, 4);

        Map<UUID, MonthlyStipend> result = calculateAll();

        assertThat(result.get(first.getStudentId()).getCalculatedAmount()).isEqualByComparingTo("50000.00");
        assertThat(result.get(second.getStudentId()).getCalculatedAmount()).isEqualByComparingTo("47500.00");
    }

    @Test
    void studentWithoutGroupFromOlderDataUsesTheCohortDays() {
        Student legacy = student(null);
        attend(legacy, days(1, 10), AttendanceStatus.PRESENT);
        Student other = student(null);
        attend(other, days(1, 20), AttendanceStatus.PRESENT);

        MonthlyStipend stipend = calculateAll().get(legacy.getStudentId());

        assertThat(stipend.getScheduledTrainingDays()).isEqualTo(20);
        assertThat(stipend.getUnmarkedDays()).isEqualTo(10);
        assertThat(stipend.getCalculatedAmount()).isEqualByComparingTo("25000.00");
    }

    // ---- enrolment -------------------------------------------------------------------

    @Test
    void studentWhoJoinedInWeekTwoIsNotPenalisedForWeekOne() {
        Student veteran = student(groupA);
        attend(veteran, GROUP_A_DAYS, AttendanceStatus.PRESENT);
        Student joiner = student(groupA);
        joiner.setEnrolledOn(LocalDate.of(2026, 5, 8));
        attend(joiner, days(8, 20), AttendanceStatus.PRESENT);

        MonthlyStipend stipend = calculateAll().get(joiner.getStudentId());

        assertThat(stipend.getAbsenceCount()).isEqualByComparingTo("0");
        assertThat(stipend.getUnmarkedDays()).isZero();
        assertThat(stipend.getEligibleTrainingDays()).isEqualTo(13);
        assertThat(stipend.getAttendancePercentage()).isEqualByComparingTo("100");
        // Prorated: paid for the 13 of 20 class days they were enrolled for.
        assertThat(stipend.getCalculatedAmount()).isEqualByComparingTo("32500.00");
    }

    @Test
    void dropoutIsPaidForTheDaysBeforeLeaving() {
        Student stayer = student(groupA);
        attend(stayer, GROUP_A_DAYS, AttendanceStatus.PRESENT);
        Student dropout = student(groupA);
        dropout.setStatus(StudentStatus.DROPPED_OUT);
        dropout.setStipendEligible(false);
        dropout.setLeftOn(LocalDate.of(2026, 5, 10));
        attend(dropout, days(1, 10), AttendanceStatus.PRESENT);

        MonthlyStipend stipend = calculateAll().get(dropout.getStudentId());

        assertThat(stipend.getUnmarkedDays()).isZero();
        assertThat(stipend.getCalculatedAmount()).isEqualByComparingTo("25000.00");
    }

    @Test
    void studentWhoLeftBeforeTheMonthIsNotPaid() {
        Student stayer = student(groupA);
        attend(stayer, GROUP_A_DAYS, AttendanceStatus.PRESENT);
        Student gone = student(groupA);
        gone.setLeftOn(LocalDate.of(2026, 4, 30));

        assertThat(calculateAll()).containsOnlyKeys(stayer.getStudentId());
    }

    // ---- unmarked days ---------------------------------------------------------------

    @Test
    void unmarkedStudentIsReportedAndChargedOneAbsence() {
        Student marked = student(groupA);
        attend(marked, GROUP_A_DAYS, AttendanceStatus.PRESENT);
        Student unmarked = student(groupA);
        unmarked.setFirstName("Aline");
        unmarked.setLastName("Uwase");
        unmarked.setGroupName("Group A");
        unmarked.setTrackName("Backend");
        attend(unmarked, GROUP_A_DAYS.stream().filter(d -> d.getDayOfMonth() != 12).toList(),
                AttendanceStatus.PRESENT);

        MonthlyStipendService.StipendRunResult result = service.calculate(PERIOD, null);

        MonthlyStipend stipend = result.stipends().stream()
                .filter(s -> s.getStudentId().equals(unmarked.getStudentId())).findFirst().orElseThrow();
        assertThat(stipend.getUnmarkedDays()).isEqualTo(1);
        assertThat(stipend.getAbsenceCount()).isEqualByComparingTo("1");
        assertThat(stipend.getCalculatedAmount()).isEqualByComparingTo("47500.00");

        assertThat(result.issues()).singleElement().satisfies(issue -> {
            assertThat(issue.getType()).isEqualTo(StipendRunIssueType.UNMARKED_DAY);
            assertThat(issue.getStudentId()).isEqualTo(unmarked.getStudentId());
            assertThat(issue.getStudentName()).isEqualTo("Aline Uwase");
            assertThat(issue.getGroupId()).isEqualTo(groupA);
            assertThat(issue.getGroupName()).isEqualTo("Group A");
            assertThat(issue.getTrackName()).isEqualTo("Backend");
            assertThat(issue.getIssueDate()).isEqualTo(LocalDate.of(2026, 5, 12));
            assertThat(issue.getTrainerName()).isEqualTo("Trainer A");
        });
        verify(issueRepository).deleteByPeriod(2026, 5);
        verify(issueRepository).saveAll(result.issues());
    }

    // ---- configuration ---------------------------------------------------------------

    @Test
    void cohortWithoutPolicyIsSkippedAndReportedWhileOthersAreCalculated() {
        Student good = student(groupA);
        attend(good, GROUP_A_DAYS, AttendanceStatus.PRESENT);
        UUID badCohort = UUID.randomUUID();
        Student bad = student(groupB);
        bad.setCohortId(badCohort);
        attend(bad, GROUP_B_DAYS, AttendanceStatus.PRESENT);
        lenient().when(policyRepository.findEffectivePolicyForCohort(eq(badCohort), any()))
                .thenReturn(Optional.empty());

        MonthlyStipendService.StipendRunResult result = service.calculate(PERIOD, null);

        assertThat(result.stipends()).extracting(MonthlyStipend::getStudentId).containsExactly(good.getStudentId());
        assertThat(result.issues()).singleElement().satisfies(issue -> {
            assertThat(issue.getType()).isEqualTo(StipendRunIssueType.COHORT_SKIPPED);
            assertThat(issue.getCohortId()).isEqualTo(badCohort);
            assertThat(issue.getReason()).contains("No enabled stipend policy");
        });
    }

    @Test
    void cohortWithoutBaseAmountOrCurrencyIsSkippedAndReported() {
        Student noAmount = student(groupA);
        noAmount.setStipendBaseAmount(null);
        Student noCurrency = student(groupA);
        noCurrency.setStipendCurrency(" ");
        attend(noAmount, GROUP_A_DAYS, AttendanceStatus.PRESENT);

        MonthlyStipendService.StipendRunResult result = service.calculate(PERIOD, null);

        assertThat(result.stipends()).isEmpty();
        assertThat(result.issues()).extracting(StipendRunIssue::getType)
                .containsExactly(StipendRunIssueType.COHORT_SKIPPED);
        verify(stipendRepository, never()).save(any());
    }

    @Test
    void invalidPolicySkipsTheCohort() {
        Student student = student(groupA);
        attend(student, GROUP_A_DAYS, AttendanceStatus.PRESENT);
        lenient().when(policyRepository.findEffectivePolicyForCohort(eq(cohortId), any()))
                .thenReturn(Optional.of(StipendPolicy.builder().policyId(UUID.randomUUID()).build()));

        MonthlyStipendService.StipendRunResult result = service.calculate(PERIOD, null);

        assertThat(result.stipends()).isEmpty();
        assertThat(result.issues()).singleElement()
                .extracting(StipendRunIssue::getReason).asString().contains("Invalid stipend policy");
    }

    // ---- stipend status ---------------------------------------------------------------

    @ParameterizedTest
    @EnumSource(value = StipendStatus.class, names = {"APPROVED", "PAID", "CANCELLED"})
    void neverOverwritesApprovedPaidOrCancelledStipends(StipendStatus status) {
        Student student = student(groupA);
        attend(student, GROUP_A_DAYS, AttendanceStatus.ABSENT);
        MonthlyStipend settled = MonthlyStipend.builder()
                .studentId(student.getStudentId())
                .status(status)
                .calculatedAmount(new BigDecimal("50000.00"))
                .build();
        existing.put(student.getStudentId(), settled);

        MonthlyStipend stipend = calculateOne();

        assertThat(stipend).isSameAs(settled);
        assertThat(stipend.getStatus()).isEqualTo(status);
        assertThat(stipend.getCalculatedAmount()).isEqualByComparingTo("50000.00");
        verify(stipendRepository, never()).save(any());
    }

    @Test
    void recalculatesCalculatedStipendWithLateCorrections() {
        Student student = student(groupA);
        attend(student, GROUP_A_DAYS, AttendanceStatus.PRESENT);
        MonthlyStipend earlier = MonthlyStipend.builder()
                .studentId(student.getStudentId())
                .status(StipendStatus.CALCULATED)
                .calculatedAmount(new BigDecimal("10.00"))
                .build();
        existing.put(student.getStudentId(), earlier);

        MonthlyStipend stipend = calculateOne();

        assertThat(stipend).isSameAs(earlier);
        assertThat(stipend.getCalculatedAmount()).isEqualByComparingTo("50000.00");
    }

    @Test
    void usesTheNewestRecordOfADay() {
        Student student = student(groupA);
        attend(student, GROUP_A_DAYS, AttendanceStatus.PRESENT);
        AttendanceRecord corrected = record(student, LocalDate.of(2026, 5, 3), AttendanceStatus.ABSENT);
        corrected.setUpdatedAt(LocalDateTime.of(2026, 5, 4, 8, 0));
        corrected.setEventVersion(2);
        records.add(corrected);

        assertThat(calculateOne().getAbsenceCount()).isEqualByComparingTo("1");
    }

    @Test
    void oneFailingStudentIsReportedAndTheRestIsCalculated() {
        Student good = student(groupA);
        attend(good, GROUP_A_DAYS, AttendanceStatus.PRESENT);
        Student broken = student(groupA);
        AttendanceRecord noStatus = record(broken, LocalDate.of(2026, 5, 1), null);
        records.add(noStatus);

        MonthlyStipendService.StipendRunResult result = service.calculate(PERIOD, UUID.randomUUID());

        assertThat(result.stipends()).extracting(MonthlyStipend::getStudentId).containsExactly(good.getStudentId());
        assertThat(result.issues()).singleElement().satisfies(issue -> {
            assertThat(issue.getType()).isEqualTo(StipendRunIssueType.STUDENT_SKIPPED);
            assertThat(issue.getStudentId()).isEqualTo(broken.getStudentId());
            assertThat(issue.getRunId()).isNotNull();
        });
    }

    @Test
    void groupWithoutClassDaysProducesNoStipend() {
        student(groupA);

        assertThat(service.calculate(PERIOD, null).stipends()).isEmpty();
        verify(issueRepository).saveAll(anyList());
    }

    // ---- helpers ---------------------------------------------------------------------

    private Student student(UUID groupId) {
        Student student = Student.builder()
                .studentId(UUID.randomUUID())
                .cohortId(cohortId)
                .groupId(groupId)
                .trackId(groupId == null ? null : UUID.randomUUID())
                .cohortStartDate(LocalDate.of(2026, 1, 1))
                .cohortEndDate(LocalDate.of(2026, 12, 31))
                .enrolledOn(LocalDate.of(2026, 1, 1))
                .status(StudentStatus.ACTIVE)
                .stipendEligible(true)
                .cohortStipendEligible(true)
                .stipendBaseAmount(BASE)
                .stipendCurrency("RWF")
                .build();
        students.add(student);
        return student;
    }

    private void attend(Student student, List<LocalDate> dates, AttendanceStatus status) {
        dates.forEach(date -> records.add(record(student, date, status)));
    }

    /** Replaces the student's status on the given days of May. */
    private void mark(Student student, AttendanceStatus status, int... daysOfMonth) {
        for (int day : daysOfMonth) {
            LocalDate date = LocalDate.of(2026, 5, day);
            records.stream()
                    .filter(r -> r.getStudentId().equals(student.getStudentId()) && r.getDate().equals(date))
                    .forEach(r -> r.setStatus(status));
        }
    }

    private AttendanceRecord record(Student student, LocalDate date, AttendanceStatus status) {
        return AttendanceRecord.builder()
                .attendanceId(UUID.randomUUID())
                .studentId(student.getStudentId())
                .cohortId(student.getCohortId())
                .groupId(student.getGroupId())
                .trackId(student.getTrackId())
                .date(date)
                .status(status)
                .eventVersion(1)
                .sessionTrainerName(groupA.equals(student.getGroupId()) ? "Trainer A" : "Trainer B")
                .updatedAt(LocalDateTime.of(2026, 5, 1, 8, 0))
                .build();
    }

    private static StipendPolicy policy(UUID cohortId) {
        return StipendPolicy.builder()
                .policyId(UUID.randomUUID())
                .cohortId(cohortId)
                .enabled(true)
                .effectiveFrom(LocalDate.of(2026, 1, 1))
                .build();
    }

    private MonthlyStipend calculateOne() {
        List<MonthlyStipend> stipends = service.calculateMonthlyStipend(PERIOD);
        assertThat(stipends).hasSize(1);
        return stipends.get(0);
    }

    private Map<UUID, MonthlyStipend> calculateAll() {
        Map<UUID, MonthlyStipend> byStudent = new HashMap<>();
        service.calculateMonthlyStipend(PERIOD).forEach(s -> byStudent.put(s.getStudentId(), s));
        return byStudent;
    }

    private static boolean inPeriod(LocalDate date) {
        return !date.isBefore(PERIOD_START) && !date.isAfter(PERIOD_END);
    }

    private static List<LocalDate> days(int from, int to) {
        return IntStream.rangeClosed(from, to).mapToObj(day -> LocalDate.of(2026, 5, day)).toList();
    }
}
