package com.stipend.service.Model;

import com.stipend.service.Enum.StipendStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "monthly_stipends",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_student_stipend_month",
                        columnNames = {"studentId", "stipendYear", "stipendMonth"}
                )
        }
)
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Data
@Schema(description = "Represents a monthly stipend calculation and payment record for a student")
public class MonthlyStipend {

    @Id
    @GeneratedValue
    @Schema(description = "Unique identifier for the monthly stipend record")
    private UUID id;

    @Schema(description = "ID of the student")
    private UUID studentId;
    @Schema(description = "ID of the cohort")
    private UUID cohortId;
    @Schema(description = "ID of the stipend policy applied")
    private UUID policyId;

    @Schema(description = "Year of the stipend period")
    private int stipendYear;
    @Schema(description = "Month of the stipend period (1-12)")
    private int stipendMonth;

    @Schema(description = "Effective absences in the month: absences (with or without notice) + unmarked days "
            + "+ floor(lates / 3). Equals the month's effective absences in the attendance app")
    @Column(precision = 6, scale = 2)
    private BigDecimal absenceCount;

    @Schema(description = "Class days the student's group held in the month (the daily value divides by this)")
    private Integer scheduledTrainingDays;
    @Schema(description = "Class days of the group within the student's enrolment")
    private Integer eligibleTrainingDays;
    @Schema(description = "Enrolled class days minus effective absences")
    private BigDecimal creditedAttendanceDays;
    @Schema(description = "Credited days / enrolled class days * 100: the month's percentage in the attendance app")
    private BigDecimal attendancePercentage;
    @Schema(description = "Same as absenceCount")
    private BigDecimal unauthorizedAbsenceDays;

    @Schema(description = "Base monthly amount of the cohort")
    private BigDecimal baseAmount;
    @Schema(description = "calculatedAmount / baseAmount * 100")
    private BigDecimal paymentPercentage;
    @Schema(description = "baseAmount * credited days / group class days, rounded HALF_UP to 2 decimals")
    private BigDecimal calculatedAmount;

    @Schema(description = "Daily value: baseAmount / class days of the group in the month")
    @Column(name = "daily_value", precision = 19, scale = 4)
    private BigDecimal dailyValue;
    @Schema(description = "Late arrivals in the month (every 3 = one absence)")
    @Column(name = "late_days")
    private Integer lateDays;
    @Schema(description = "Class days of the group with no record for the student (each = one absence)")
    @Column(name = "unmarked_days")
    private Integer unmarkedDays;
    @Schema(description = "Group the student was in when calculated")
    @Column(name = "group_id")
    private UUID groupId;

    @Schema(description = "Currency code for the payment")
    private String currency;

    @Enumerated(EnumType.STRING)
    @Schema(description = "Current status of the stipend payment")
    private StipendStatus status;

    @Schema(description = "User who approved the payment")
    private String approvedBy;
    @Schema(description = "Comment regarding the approval")
    private String approvalComment;
    @Schema(description = "Timestamp when the payment was approved")
    private Instant approvedAt;
    @Schema(description = "Reference number for the payment")
    private String paymentReference;
    @Schema(description = "Timestamp when the payment was made")
    private Instant paidAt;

    @Schema(description = "Timestamp when the stipend was calculated")
    private Instant calculatedAt;
    @Schema(description = "Timestamp when the record was last updated")
    private Instant updatedAt;
}
