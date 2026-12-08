package wonit.chainone.backend.domain.summary.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.summary.dto.response.LoanSummaryResponse;
import wonit.chainone.backend.domain.summary.dto.response.OperationSummaryResponse;
import wonit.chainone.backend.domain.summary.dto.response.ReviewSummaryResponse;
import wonit.chainone.backend.domain.summary.service.EmployeeSummaryService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;

@RestController
@RequestMapping("/api/v1/employees/summary")
@RequiredArgsConstructor
@Tag(name = "은행 대시보드 업무 현황 집계 API")
public class EmployeeSummaryController {
    private final EmployeeSummaryService summaryService;

    @GetMapping("/review")
    @Operation(summary = "심사 대시보드 업무 현황 조회",
            description = "공통 항목 + 신보 심사 중, 오늘 처리")
    public ApiResponse<ReviewSummaryResponse> review(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("심사 업무 현황을 조회했습니다.", summaryService.review(jwt));
    }

    @GetMapping("/loan")
    @Operation(summary = "여신 대시보드 업무 현황 조회",
            description = "공통 항목 + 위험(70점 이상) 기업 수, 대출 잔액 합계")
    public ApiResponse<LoanSummaryResponse> loan(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("여신 업무 현황을 조회했습니다.", summaryService.loan(jwt));
    }

    @GetMapping("/operation")
    @Operation(summary = "운영 대시보드 업무 현황 조회",
            description = "공통 항목 + 대출 잔액 합계, 잔여 보증 여력")
    public ApiResponse<OperationSummaryResponse> operation(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("운영 업무 현황을 조회했습니다.", summaryService.operation(jwt));
    }
}
