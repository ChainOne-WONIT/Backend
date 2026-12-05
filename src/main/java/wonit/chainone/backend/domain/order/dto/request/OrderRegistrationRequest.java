package wonit.chainone.backend.domain.order.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record OrderRegistrationRequest(
        @NotNull Long supplierId,
        @NotBlank @Size(max = 255) String itemName,
        @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal quantity,
        @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal orderAmount,
        @NotNull LocalDate deliveryDueDate,
        @NotBlank @Size(max = 255) String deliveryLocation,
        @NotNull LocalDate expectedPaymentDate,
        @Schema(description = "현재 저장 컬럼이 없어 저장되지 않는 화면 메모") String memo,
        @Positive @Schema(description = "근거가 되는 받은 발주 ID. 생략하거나 null이면 독립 발주")
        Long parentOrderId
) {
}
