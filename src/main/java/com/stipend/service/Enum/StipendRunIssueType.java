package com.stipend.service.Enum;

public enum StipendRunIssueType {
    /** No record for the student on a day their group met: charged as one absence. */
    UNMARKED_DAY,
    /** The cohort's configuration is incomplete (no policy, base amount or currency): not calculated. */
    COHORT_SKIPPED,
    /** One student could not be calculated; the rest of the run went on. */
    STUDENT_SKIPPED
}
