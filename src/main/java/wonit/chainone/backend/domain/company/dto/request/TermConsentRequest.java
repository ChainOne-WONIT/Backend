package wonit.chainone.backend.domain.company.dto.request;

import jakarta.validation.constraints.NotNull;

public record TermConsentRequest(@NotNull Long termId, @NotNull Boolean agreed) {
}
