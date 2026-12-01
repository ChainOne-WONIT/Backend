package wonit.chainone.backend.domain.credit.dto.response;

import java.util.List;

public record ReviewApplicationPageResponse(
        List<ReviewApplicationSummary> content,
        long totalElements,
        int page,
        int size,
        int totalPages
) {
}
