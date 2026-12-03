package com.stipend.service.Event;


import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record StudentRegisteredEvent(
        UUID eventId,
        UUID studentId,
        String firstName,
        String lastName,
        UUID programId,
        UUID cohortId,
        Instant registeredAt,
        Instant cohortStartDate,
        Instant cohortEndDate,
        Instant registrationDate,
        Boolean stipendEligible,
        BigDecimal monthlyStipendAmount,
        String stipendCurrency,
        int version,
        UUID groupId,
        String groupName,
        UUID trackId,
        String trackName,
        LocalDate enrolledOn,
        LocalDate leftOn
) {
    /** An event without group and enrolment information (sent before groups existed). */
    public StudentRegisteredEvent(UUID eventId, UUID studentId, String firstName, String lastName, UUID programId,
                                  UUID cohortId, Instant registeredAt, Instant cohortStartDate, Instant cohortEndDate,
                                  Instant registrationDate, Boolean stipendEligible, BigDecimal monthlyStipendAmount,
                                  String stipendCurrency, int version) {
        this(eventId, studentId, firstName, lastName, programId, cohortId, registeredAt, cohortStartDate,
                cohortEndDate, registrationDate, stipendEligible, monthlyStipendAmount, stipendCurrency, version,
                null, null, null, null, null, null);
    }
}
