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
import com.stipend.service.attendance.AttendanceRules;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.*;

/**
 * Monthly stipends: base amount minus (effective absences x daily value).
 * <ul>
 *   <li>Effective absences follow {@link AttendanceRules}, the same rules the attendance
 *       app scores with: absences with or without notice, unmarked days, and every 3 lates.</li>
 *   <li>Class days are the days the student's group met (anyone in the group has a record).
 *       A student is never charged for another group's days.</li>
 *   <li>Daily value = base / class days the student's group held in the month.</li>
 *   <li>Only days within the student's enrolment count; days before joining or after
 *       leaving are not paid (prorated): amount = base x (enrolled class days - effective
 *       absences) / group class days.</li>
 *   <li>APPROVED, PAID and CANCELLED stipends are never overwritten.</li>
 *   <li>A cohort with bad configuration is skipped and reported; the rest of the month runs.</li>
 * </ul>
 */
@Service
public class MonthlyStipendService {

    private static final Logger log = LoggerFactory.getLogger(MonthlyStipendService.class);
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private final StudentRegistrationRepository studentRegistrationRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final MonthlyStipendRepository monthlyStipendRepository;
    private final StipendPolicyRepository stipendPolicyRepository;
    private final StipendRunIssueRepository runIssueRepository;
    private final ZoneId businessTimeZone;

    public MonthlyStipendService(
            StudentRegistrationRepository studentRegistrationRepository,
            AttendanceRecordRepository attendanceRecordRepository,
            MonthlyStipendRepository monthlyStipendRepository,
            StipendPolicyRepository stipendPolicyRepository,
            StipendRunIssueRepository runIssueRepository,
            @Value("${app.registration.business-time-zone:Africa/Kigali}") String businessTimeZone
    ) {
        this.studentRegistrationRepository = studentRegistrationRepository;
        this.attendanceRecordRepository = attendanceRecordRepository;
        this.monthlyStipendRepository = monthlyStipendRepository;
        this.stipendPolicyRepository = stipendPolicyRepository;
        this.runIssueRepository = runIssueRepository;
        this.businessTimeZone = ZoneId.of(businessTimeZone);
    }

    /** The stipends calculated (or kept, when already approved) and the run report. */
    public record StipendRunResult(List<MonthlyStipend> stipends, List<StipendRunIssue> issues) {
        public long count(StipendRunIssueType type) {
            return issues.stream().filter(i -> i.getType() == type).count();
        }
    }

    @Transactional
    public List<MonthlyStipend> calculateMonthlyStipend(YearMonth period) {
        return calculate(period, null).stipends();
    }

    /**
     * Calculates every stipend of the month and replaces the month's run report.
     *
     * @param runId the scheduled run, or null for a manual calculation
     */
    @Transactional
    public StipendRunResult calculate(YearMonth period, UUID runId) {
        Objects.requireNonNull(period, "period must not be null");
        Run run = new Run(period, runId);

        Map<UUID, List<Student>> byCohort = new TreeMap<>();
        for (Student student : studentRegistrationRepository.findStipendCandidates(
                period.atDay(1), StudentStatus.ACTIVE, StudentStatus.DROPPED_OUT)) {
            if (overlapsPeriod(student, period)) {
                byCohort.computeIfAbsent(student.getCohortId(), k -> new ArrayList<>()).add(student);
            }
        }

        List<MonthlyStipend> stipends = new ArrayList<>();
        for (Map.Entry<UUID, List<Student>> cohort : byCohort.entrySet()) {
            Optional<StipendPolicy> policy = cohortPolicy(cohort.getKey(), cohort.getValue(), run);
            if (policy.isEmpty()) {
                continue;
            }
            for (Student student : cohort.getValue()) {
                try {
                    calculateForStudent(student, policy.get(), run).ifPresent(stipends::add);
                } catch (RuntimeException e) {
                    log.error("Stipend for student {} in {} could not be calculated", student.getStudentId(), period, e);
                    run.issue(StipendRunIssueType.STUDENT_SKIPPED, student, null, null, e.getMessage());
                }
            }
        }

        runIssueRepository.deleteByPeriod(period.getYear(), period.getMonthValue());
        runIssueRepository.saveAll(run.issues);
        StipendRunResult result = new StipendRunResult(stipends, List.copyOf(run.issues));
        log.info("Stipends for {}: {} calculated, {} unmarked day(s), {} cohort(s) and {} student(s) skipped",
                period, stipends.size(), result.count(StipendRunIssueType.UNMARKED_DAY),
                result.count(StipendRunIssueType.COHORT_SKIPPED), result.count(StipendRunIssueType.STUDENT_SKIPPED));
        return result;
    }

    /**
     * The cohort's effective policy, or empty (and a COHORT_SKIPPED issue) when the cohort
     * cannot be calculated: no enabled policy, an invalid one, or no base amount or currency.
     */
    private Optional<StipendPolicy> cohortPolicy(UUID cohortId, List<Student> students, Run run) {
        LocalDate effectiveDate = max(run.periodStart, students.get(0).getCohortStartDate());
        String problem = null;
        StipendPolicy policy = stipendPolicyRepository.findEffectivePolicyForCohort(cohortId, effectiveDate).orElse(null);
        if (policy == null) {
            problem = "No enabled stipend policy for cohort " + cohortId + " on " + effectiveDate;
        } else {
            try {
                policy.validate();
            } catch (IllegalArgumentException e) {
                problem = "Invalid stipend policy " + policy.getPolicyId() + ": " + e.getMessage();
            }
        }
        if (problem == null && students.stream().noneMatch(MonthlyStipendService::hasAmountAndCurrency)) {
            problem = "Cohort " + cohortId + " has no stipend base amount or currency";
        }
        if (problem != null) {
            log.warn("Skipping {} student(s) of cohort {} for {}: {}", students.size(), cohortId, run.period, problem);
            run.issues.add(run.base(StipendRunIssueType.COHORT_SKIPPED).cohortId(cohortId).reason(problem).build());
            return Optional.empty();
        }
        return Optional.of(policy);
    }

    private Optional<MonthlyStipend> calculateForStudent(Student student, StipendPolicy policy, Run run) {
        if (!hasAmountAndCurrency(student)) {
            run.issue(StipendRunIssueType.STUDENT_SKIPPED, student, null, null,
                    "Student has no stipend base amount or currency");
            return Optional.empty();
        }
        BigDecimal baseAmount = student.getStipendBaseAmount();

        LocalDate enrolledFrom = max(run.periodStart, enrolmentStart(student));
        LocalDate enrolledTo = min(run.periodEnd, enrolmentEnd(student));
        if (enrolledFrom.isAfter(enrolledTo)) {
            return Optional.empty();
        }

        Map<LocalDate, AttendanceStatus> records = latestPerDay(
                attendanceRecordRepository.findByStudentIdAndCohortIdAndDateBetween(
                        student.getStudentId(), student.getCohortId(), run.periodStart, run.periodEnd));

        // Every day the student's group met this month, plus any day the student has a record.
        SortedSet<LocalDate> groupDays = new TreeSet<>(groupClassDays(student, run));
        groupDays.addAll(records.keySet());
        if (groupDays.isEmpty()) {
            return Optional.empty();
        }

        List<LocalDate> enrolledDays = groupDays.stream()
                .filter(day -> !day.isBefore(enrolledFrom) && !day.isAfter(enrolledTo))
                .toList();
        if (enrolledDays.isEmpty()) {
            return Optional.empty();
        }
        Map<LocalDate, AttendanceStatus> enrolledRecords = new HashMap<>();
        records.forEach((day, status) -> {
            if (!day.isBefore(enrolledFrom) && !day.isAfter(enrolledTo)) enrolledRecords.put(day, status);
        });

        AttendanceRules.Tally tally = AttendanceRules.tally(enrolledDays, enrolledRecords);
        for (LocalDate day : tally.unmarkedDates()) {
            run.issue(StipendRunIssueType.UNMARKED_DAY, student, day, run.trainer(student, day, this), null);
        }

        int groupClassDays = groupDays.size();
        BigDecimal credited = BigDecimal.valueOf(tally.creditedDays());
        BigDecimal calculatedAmount = baseAmount.multiply(credited)
                .divide(BigDecimal.valueOf(groupClassDays), 2, RoundingMode.HALF_UP);
        BigDecimal dailyValue = baseAmount.divide(BigDecimal.valueOf(groupClassDays), 4, RoundingMode.HALF_UP);
        BigDecimal attendancePercentage = credited.multiply(ONE_HUNDRED)
                .divide(BigDecimal.valueOf(tally.classDays()), 6, RoundingMode.HALF_UP);
        BigDecimal paymentPercentage = baseAmount.signum() == 0 ? BigDecimal.ZERO
                : calculatedAmount.multiply(ONE_HUNDRED).divide(baseAmount, 2, RoundingMode.HALF_UP);
        BigDecimal effectiveAbsences = BigDecimal.valueOf(tally.effectiveAbsences());

        MonthlyStipend stipend = monthlyStipendRepository
                .findByStudentIdAndStipendYearAndStipendMonth(
                        student.getStudentId(), run.period.getYear(), run.period.getMonthValue())
                .orElseGet(MonthlyStipend::new);

        if (stipend.getStatus() == StipendStatus.APPROVED
                || stipend.getStatus() == StipendStatus.PAID
                || stipend.getStatus() == StipendStatus.CANCELLED) {
            return Optional.of(stipend);
        }

        Instant now = Instant.now();
        stipend.setStudentId(student.getStudentId());
        stipend.setCohortId(student.getCohortId());
        stipend.setGroupId(student.getGroupId());
        stipend.setPolicyId(policy.getPolicyId());
        stipend.setStipendYear(run.period.getYear());
        stipend.setStipendMonth(run.period.getMonthValue());
        stipend.setAbsenceCount(effectiveAbsences);
        stipend.setUnauthorizedAbsenceDays(effectiveAbsences);
        stipend.setLateDays(tally.late());
        stipend.setUnmarkedDays(tally.unmarked());
        stipend.setScheduledTrainingDays(groupClassDays);
        stipend.setEligibleTrainingDays(tally.classDays());
        stipend.setCreditedAttendanceDays(credited);
        stipend.setAttendancePercentage(attendancePercentage);
        stipend.setBaseAmount(baseAmount);
        stipend.setDailyValue(dailyValue);
        stipend.setPaymentPercentage(paymentPercentage);
        stipend.setCalculatedAmount(calculatedAmount);
        stipend.setCurrency(student.getStipendCurrency());
        stipend.setStatus(StipendStatus.CALCULATED);
        stipend.setCalculatedAt(now);
        stipend.setUpdatedAt(now);
        return Optional.of(monthlyStipendRepository.save(stipend));
    }

    /** Class days of the student's group; the whole cohort's days for students without a group (older data). */
    private List<LocalDate> groupClassDays(Student student, Run run) {
        return student.getGroupId() != null
                ? attendanceRecordRepository.findDistinctAttendanceDatesByGroupIdAndDateBetween(
                        student.getGroupId(), run.periodStart, run.periodEnd)
                : attendanceRecordRepository.findDistinctAttendanceDatesByCohortIdAndDateBetween(
                        student.getCohortId(), run.periodStart, run.periodEnd);
    }

    private Map<LocalDate, String> trainersOf(Student student, Run run) {
        List<Object[]> rows = student.getGroupId() != null
                ? attendanceRecordRepository.findTrainersByGroupIdAndDateBetween(
                        student.getGroupId(), run.periodStart, run.periodEnd)
                : attendanceRecordRepository.findTrainersByCohortIdAndDateBetween(
                        student.getCohortId(), run.periodStart, run.periodEnd);
        Map<LocalDate, String> trainers = new HashMap<>();
        if (rows != null) {
            for (Object[] row : rows) trainers.put((LocalDate) row[0], (String) row[1]);
        }
        return trainers;
    }

    /** The newest record per day (by update time, then event version). */
    private static Map<LocalDate, AttendanceStatus> latestPerDay(List<AttendanceRecord> attendanceRecords) {
        Comparator<AttendanceRecord> newest = Comparator
                .comparing(AttendanceRecord::getUpdatedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparingInt(AttendanceRecord::getEventVersion);
        Map<LocalDate, AttendanceRecord> daily = new HashMap<>();
        for (AttendanceRecord record : attendanceRecords) {
            if (record.getStatus() == null) {
                throw new IllegalStateException("Attendance record has no status for date " + record.getDate());
            }
            daily.merge(record.getDate(), record, (existing, incoming) ->
                    newest.compare(existing, incoming) <= 0 ? incoming : existing);
        }
        Map<LocalDate, AttendanceStatus> statuses = new HashMap<>();
        daily.forEach((day, record) -> statuses.put(day, record.getStatus()));
        return statuses;
    }

    private LocalDate enrolmentStart(Student student) {
        LocalDate joined = student.getEnrolledOn();
        if (joined == null && student.getRegistrationDate() != null) {
            joined = student.getRegistrationDate().atZone(businessTimeZone).toLocalDate();
        }
        return joined == null ? student.getCohortStartDate() : max(student.getCohortStartDate(), joined);
    }

    private static LocalDate enrolmentEnd(Student student) {
        return student.getLeftOn() == null ? student.getCohortEndDate() : min(student.getCohortEndDate(), student.getLeftOn());
    }

    private boolean overlapsPeriod(Student student, YearMonth period) {
        return !enrolmentStart(student).isAfter(period.atEndOfMonth())
                && !enrolmentEnd(student).isBefore(period.atDay(1));
    }

    private static boolean hasAmountAndCurrency(Student student) {
        return student.getStipendBaseAmount() != null
                && student.getStipendCurrency() != null
                && !student.getStipendCurrency().isBlank();
    }

    private static LocalDate max(LocalDate first, LocalDate second) {
        return first.isAfter(second) ? first : second;
    }

    private static LocalDate min(LocalDate first, LocalDate second) {
        return first.isBefore(second) ? first : second;
    }

    /** State of one calculation: the period, the report and a trainer lookup per group. */
    private static final class Run {
        final YearMonth period;
        final LocalDate periodStart;
        final LocalDate periodEnd;
        final UUID runId;
        final List<StipendRunIssue> issues = new ArrayList<>();
        final Instant now = Instant.now();
        private final Map<UUID, Map<LocalDate, String>> trainers = new HashMap<>();

        Run(YearMonth period, UUID runId) {
            this.period = period;
            this.periodStart = period.atDay(1);
            this.periodEnd = period.atEndOfMonth();
            this.runId = runId;
        }

        String trainer(Student student, LocalDate day, MonthlyStipendService service) {
            UUID key = student.getGroupId() != null ? student.getGroupId() : student.getCohortId();
            return trainers.computeIfAbsent(key, k -> service.trainersOf(student, this)).get(day);
        }

        StipendRunIssue.StipendRunIssueBuilder base(StipendRunIssueType type) {
            return StipendRunIssue.builder()
                    .periodYear(period.getYear())
                    .periodMonth(period.getMonthValue())
                    .runId(runId)
                    .type(type)
                    .createdAt(now);
        }

        void issue(StipendRunIssueType type, Student student, LocalDate day, String trainer, String reason) {
            issues.add(base(type)
                    .cohortId(student.getCohortId())
                    .studentId(student.getStudentId())
                    .studentName(student.displayName())
                    .groupId(student.getGroupId())
                    .groupName(student.getGroupName())
                    .trackId(student.getTrackId())
                    .trackName(student.getTrackName())
                    .issueDate(day)
                    .trainerName(trainer)
                    .reason(reason)
                    .build());
        }
    }
}
