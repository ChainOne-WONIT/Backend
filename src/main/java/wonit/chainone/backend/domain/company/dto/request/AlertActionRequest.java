package wonit.chainone.backend.domain.company.dto.request;

import jakarta.validation.constraints.NotBlank;

// actionType: 관찰 강화 / 거래처 통지 / 담당자 면담 / 조치 완료
public record AlertActionRequest(
        @NotBlank String actionType
) {
}
