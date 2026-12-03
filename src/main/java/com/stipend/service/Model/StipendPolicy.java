package com.stipend.service.Model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "stipend_policies")
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Getter
@Setter
@Schema(description = "Says that, and from when, a cohort's students are paid a stipend")
public class StipendPolicy {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Schema(description = "Unique identifier for the stipend policy")
    private UUID policyId;

    @Schema(description = "ID of the program this policy applies to")
    private UUID programId;

    @Schema(description = "ID of the cohort this policy applies to")
    private UUID cohortId;

    @Schema(description = "Whether the policy is currently active")
    private boolean enabled;

    @Schema(description = "Effective start date of the policy")
    private LocalDate effectiveFrom;

    @Schema(description = "Effective end date of the policy")
    private LocalDate effectiveTo;

    @OneToMany(
            mappedBy = "policy",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    @Builder.Default
    @Schema(description = "Historical payment tiers. No longer used: pay is base minus effective absences "
            + "times the daily value")
    private List<StipendTier> tiers = new ArrayList<>();

    @Schema(description = "Timestamp when the policy was created")
    private Instant createdAt;

    @Schema(description = "Timestamp when the policy was last updated")
    private Instant updatedAt;

    /**
     * A policy says that, and from when, a cohort's students are paid. The amount follows
     * from the absence rules (base - effective absences x daily value); tiers no longer
     * apply and are kept only as history.
     */
    public void validate() {
        if (effectiveFrom == null) {
            throw new IllegalArgumentException("Policy effectiveFrom is required");
        }
        if (effectiveTo != null && effectiveTo.isBefore(effectiveFrom)) {
            throw new IllegalArgumentException(
                    "Policy effectiveTo cannot be before effectiveFrom"
            );
        }
    }
}
