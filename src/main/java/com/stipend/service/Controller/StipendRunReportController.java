package com.stipend.service.Controller;

import com.stipend.service.DTO.StipendRunReportDTO;
import com.stipend.service.Repository.StipendRunIssueRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Read-only: the report of the latest stipend calculation of a month. */
@RestController
@RequestMapping("/api/v1/stipend-runs")
@Tag(name = "Stipend runs")
public class StipendRunReportController {

    private final StipendRunIssueRepository issueRepository;

    public StipendRunReportController(StipendRunIssueRepository issueRepository) {
        this.issueRepository = issueRepository;
    }

    @GetMapping("/{year}/{month}/report")
    @Operation(summary = "Report of the month's latest stipend calculation",
            description = "Unmarked days (student, group, track, date, trainer) that were charged as absences, "
                    + "cohorts skipped for missing configuration, and students that could not be calculated.")
    @Transactional(readOnly = true)
    public ResponseEntity<StipendRunReportDTO> report(@PathVariable int year, @PathVariable int month) {
        if (month < 1 || month > 12) {
            throw new IllegalArgumentException("month must be between 1 and 12");
        }
        return ResponseEntity.ok(StipendRunReportDTO.of(year, month,
                issueRepository.findByPeriodYearAndPeriodMonthOrderByTypeAscIssueDateAscStudentNameAsc(year, month)));
    }
}
