package com.stipend.service.Model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** A policy only says from when a cohort is paid; tiers no longer affect pay. */
class StipendPolicyTest {

    @Test
    void validateAcceptsPolicyWithoutTiers() {
        assertDoesNotThrow(() -> policy(LocalDate.of(2026, 1, 1), null).validate());
    }

    @Test
    void validateIgnoresHistoricalTiers() {
        StipendPolicy policy = policy(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
        policy.getTiers().add(StipendTier.builder()
                .minimumAttendancePercentage(new BigDecimal("85"))
                .paymentPercentage(new BigDecimal("75"))
                .build());

        assertDoesNotThrow(policy::validate);
    }

    @Test
    void validateRejectsMissingEffectiveStartDate() {
        assertThrows(IllegalArgumentException.class, () -> policy(null, null).validate());
    }

    @Test
    void validateRejectsEndDateBeforeStartDate() {
        assertThrows(IllegalArgumentException.class,
                () -> policy(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 1, 31)).validate());
    }

    private static StipendPolicy policy(LocalDate effectiveFrom, LocalDate effectiveTo) {
        return StipendPolicy.builder()
                .effectiveFrom(effectiveFrom)
                .effectiveTo(effectiveTo)
                .tiers(new ArrayList<>(List.of()))
                .build();
    }
}
