package wonit.chainone.backend.domain.company.dto.response;

import java.time.LocalDateTime;

/**
 * [R0320] 기업 심사 정보 수정 이력 한 줄.
 * content는 DB 값이 아니라 수정으로 생긴 심사 정보와 직전 심사 정보를 비교해 만든 문구입니다.
 */
public record CreditInfoLogResponse(
        Long logId,
        LocalDateTime createdAt,
        Long companyId,
        String companyName,
        String employeeName,
        String content,
        String reason
) {
}
