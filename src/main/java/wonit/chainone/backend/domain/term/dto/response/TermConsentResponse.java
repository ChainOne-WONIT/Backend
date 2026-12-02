package wonit.chainone.backend.domain.term.dto.response;

import java.time.LocalDateTime;

public record TermConsentResponse(Long termId, Boolean agreed, LocalDateTime updatedAt) {
}
