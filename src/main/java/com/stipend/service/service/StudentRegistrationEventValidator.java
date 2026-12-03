package com.stipend.service.service;

import com.stipend.service.Event.StudentRegisteredEvent;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class StudentRegistrationEventValidator {

    public void validate(StudentRegisteredEvent event) {
        if (event == null) {
            throw new IllegalArgumentException(
                    "Student registration event cannot be null"
            );
        }

        if (event.eventId() == null) {
            throw new IllegalArgumentException("eventId is required");
        }

        if (event.studentId() == null) {
            throw new IllegalArgumentException("studentId is required");
        }


        // Names are optional: an invited student has none until they complete their
        // profile, and the attendance service sends the event again when they do.
        if ((event.groupId() == null) != (event.trackId() == null)) {
            throw new IllegalArgumentException("groupId and trackId must be sent together");
        }
        if (event.enrolledOn() != null && event.leftOn() != null && event.leftOn().isBefore(event.enrolledOn())) {
            throw new IllegalArgumentException("leftOn must not be before enrolledOn");
        }

        if (event.programId() == null) {
            throw new IllegalArgumentException("programId is required");
        }

        if (event.cohortId() == null) {
            throw new IllegalArgumentException("cohortId is required");
        }

        if (event.cohortStartDate() == null) {
            throw new IllegalArgumentException("cohortStartDate is required");
        }

        if (event.cohortEndDate() == null) {
            throw new IllegalArgumentException("cohortEndDate is required");
        }

        if (event.cohortEndDate().isBefore(event.cohortStartDate())) {
            throw new IllegalArgumentException(
                    "cohortEndDate must not be before cohortStartDate"
            );
        }

        if (event.registeredAt() == null) {
            throw new IllegalArgumentException("registeredAt is required");
        }

        if (event.registrationDate() == null) {
            throw new IllegalArgumentException("registrationDate is required");
        }

        if (event.stipendEligible() == null) {
            throw new IllegalArgumentException("stipendEligible is required");
        }

        if (event.stipendEligible()) {
            BigDecimal amount = event.monthlyStipendAmount();
            if (amount == null || amount.signum() < 0) {
                throw new IllegalArgumentException(
                        "monthlyStipendAmount must be non-negative when stipendEligible is true"
                );
            }
            if (event.stipendCurrency() == null || event.stipendCurrency().isBlank()) {
                throw new IllegalArgumentException(
                        "stipendCurrency is required when stipendEligible is true"
                );
            }
        }

        if (event.version() < 1) {
            throw new IllegalArgumentException(
                    "version must be greater than or equal to 1"
            );
        }
    }
}
