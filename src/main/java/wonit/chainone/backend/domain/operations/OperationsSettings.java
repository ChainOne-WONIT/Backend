package wonit.chainone.backend.domain.operations;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record OperationsSettings(@Valid @NotNull Grade grade, @Valid @NotNull Weights weights,
                                 @Valid @NotNull Stages stages) {
    public record Grade(@NotNull BigDecimal stableBelow, @NotNull BigDecimal excludeFrom,
                        @NotNull BigDecimal perOrderRatio) {}
    public record Weights(@NotNull BigDecimal payDelay, @NotNull BigDecimal repayDelay,
                          @NotNull BigDecimal orderDrop, @NotNull BigDecimal deliveryDelay,
                          @NotNull BigDecimal event) {}
    public record Stages(@NotNull BigDecimal watch, @NotNull BigDecimal caution, @NotNull BigDecimal alert) {}
}
