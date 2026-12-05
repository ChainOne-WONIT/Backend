package wonit.chainone.backend.domain.company.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

/**
 * 기업 심사 정보 수정 요청. 보내지 않은(null) 값은 직전 심사 정보 값을 그대로 씁니다.
 */
public record CreditInfoUpdateRequest(
        @PositiveOrZero Integer businessYears,
        @PositiveOrZero BigDecimal revenue,
        @PositiveOrZero BigDecimal totalLiabilities,
        @PositiveOrZero BigDecimal totalEquity,
        Boolean hasDelinquency,
        Boolean hasTaxArrears,
        Boolean hasBankruptcy,
        @NotBlank String reason
) {
}
