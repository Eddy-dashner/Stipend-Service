package com.stipend.service.Repository;

import com.stipend.service.Model.StipendRunIssue;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface StipendRunIssueRepository extends JpaRepository<StipendRunIssue, UUID> {

    @Modifying
    @Query("delete from StipendRunIssue issue where issue.periodYear = :year and issue.periodMonth = :month")
    int deleteByPeriod(@Param("year") int year, @Param("month") int month);

    List<StipendRunIssue> findByPeriodYearAndPeriodMonthOrderByTypeAscIssueDateAscStudentNameAsc(int year, int month);
}
