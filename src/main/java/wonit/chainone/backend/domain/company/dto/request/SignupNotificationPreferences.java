package wonit.chainone.backend.domain.company.dto.request;

import jakarta.validation.constraints.NotNull;

public record SignupNotificationPreferences(
        @NotNull Boolean orderProgressEmail,
        @NotNull Boolean orderProgressSms,
        @NotNull Boolean supplyChainRiskEmail,
        @NotNull Boolean supplyChainRiskSms
) {
}
