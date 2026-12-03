package com.stipend.service.DTO;

import com.stipend.service.Enum.StipendRunIssueType;
import com.stipend.service.Model.StipendRunIssue;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Schema(description = "Report of the latest stipend calculation for a month")
public record StipendRunReportDTO(
        int year,
        int month,
        @Schema(description = "Students with no record on a day their group met; each day was charged as one absence")
        List<Issue> unmarkedDays,
        @Schema(description = "Cohorts not calculated because of missing configuration")
        List<Issue> skippedCohorts,
        @Schema(description = "Students not calculated, with the reason")
        List<Issue> skippedStudents
) {
    public record Issue(
            StipendRunIssueType type,
            UUID cohortId,
            UUID studentId,
            String studentName,
            UUID groupId,
            String groupName,
            UUID trackId,
            String trackName,
            LocalDate date,
            String trainerName,
            String reason,
            Instant reportedAt
    ) {
        public static Issue from(StipendRunIssue issue) {
            return new Issue(issue.getType(), issue.getCohortId(), issue.getStudentId(), issue.getStudentName(),
                    issue.getGroupId(), issue.getGroupName(), issue.getTrackId(), issue.getTrackName(),
                    issue.getIssueDate(), issue.getTrainerName(), issue.getReason(), issue.getCreatedAt());
        }
    }

    public static StipendRunReportDTO of(int year, int month, List<StipendRunIssue> issues) {
        return new StipendRunReportDTO(year, month,
                select(issues, StipendRunIssueType.UNMARKED_DAY),
                select(issues, StipendRunIssueType.COHORT_SKIPPED),
                select(issues, StipendRunIssueType.STUDENT_SKIPPED));
    }

    private static List<Issue> select(List<StipendRunIssue> issues, StipendRunIssueType type) {
        return issues.stream().filter(i -> i.getType() == type).map(Issue::from).toList();
    }
}
