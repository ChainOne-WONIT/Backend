package wonit.chainone.backend.domain.term.dto.request;

import jakarta.validation.constraints.NotNull;

public record TermConsentUpdateRequest(@NotNull(message = "agreed는 필수입니다.") Boolean agreed) {
}
