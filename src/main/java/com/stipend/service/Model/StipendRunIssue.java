package com.stipend.service.Model;

import com.stipend.service.Enum.StipendRunIssueType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** One line of a month's stipend run report. Each calculation replaces the month's report. */
@Entity
@Table(name = "monthly_stipend_run_issues",
        indexes = @Index(name = "idx_run_issue_period", columnList = "period_year, period_month"))
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Data
@Schema(description = "A problem found by a monthly stipend run")
public class StipendRunIssue {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "period_year", nullable = false)
    private int periodYear;

    @Column(name = "period_month", nullable = false)
    private int periodMonth;

    @Schema(description = "The scheduled run that found it; null for a manual calculation")
    @Column(name = "run_id")
    private UUID runId;

    @Enumerated(EnumType.STRING)
    @Column(name = "issue_type", nullable = false, length = 32)
    private StipendRunIssueType type;

    @Column(name = "cohort_id")
    private UUID cohortId;

    @Column(name = "student_id")
    private UUID studentId;

    @Column(name = "student_name")
    private String studentName;

    @Column(name = "group_id")
    private UUID groupId;

    @Column(name = "group_name")
    private String groupName;

    @Column(name = "track_id")
    private UUID trackId;

    @Column(name = "track_name")
    private String trackName;

    @Schema(description = "The unmarked class day")
    @Column(name = "issue_date")
    private LocalDate issueDate;

    @Schema(description = "Who took the group's register that day")
    @Column(name = "trainer_name")
    private String trainerName;

    @Column(name = "reason", length = 1000)
    private String reason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
