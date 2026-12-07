package wonit.chainone.backend.domain.loan.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.loan.dto.response.LoanDetailResponse;
import wonit.chainone.backend.domain.loan.dto.response.LoanSummaryResponse;
import wonit.chainone.backend.domain.loan.service.LoanService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.code.GeneralSuccessCode;

@RestController
@RequiredArgsConstructor
@Tag(name = "여신 대출 API")
public class LoanController {
    private final LoanService loanService;

    @GetMapping("/api/v1/loans")
    @Operation(summary = "[L0100·L0210·L0220·L0240] 대출 목록",
            description = "생산자금 대출 목록을 최근 신청 순으로 조회합니다. 은행 직원(REVIEWER, ADMIN)만 호출할 수 있습니다.")
    public ApiResponse<List<LoanSummaryResponse>> getLoans(
            @Parameter(description = "대출 상태. 여러 개는 쉼표로 (예: REQUESTED,HOLD). 없으면 전체")
            @RequestParam(required = false) String status,
            @Parameter(description = "신청 기업 이름에 포함된 글자")
            @RequestParam(required = false) String companyName,
            @Parameter(description = "신청 기업 ID (L0240 받는 기업의 대출)")
            @RequestParam(required = false) Long companyId
    ) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                loanService.getLoans(status, companyName, companyId));
    }

    @GetMapping("/api/v1/loans/{loanId}")
    @Operation(summary = "[L0230] 대출 상세",
            description = "조회 사유를 받아 대출 상세를 조회하고, 조회 기록을 처리 기록(log)에 남깁니다. "
                    + "은행 직원(REVIEWER, ADMIN)만 호출할 수 있습니다.")
    public ApiResponse<LoanDetailResponse> getLoan(
            @Parameter(description = "대출 ID") @PathVariable Long loanId,
            @Parameter(description = "조회 사유: 승인 심사 / 사후관리 / 고객 문의 대응")
            @RequestParam(required = false) String reason,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                loanService.getLoan(loanId, employeeId(jwt), reason));
    }

    /** 토큰 subject는 "EMPLOYEE:{직원 id}" 형식입니다. */
    private Long employeeId(Jwt jwt) {
        String subject = jwt.getSubject();
        return Long.valueOf(subject.substring(subject.indexOf(':') + 1));
    }
}
