package wonit.chainone.backend.domain.loan.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.RequestBody;
import wonit.chainone.backend.domain.loan.dto.request.LoanHoldRequest;
import wonit.chainone.backend.domain.loan.dto.response.LoanApprovalResponse;
import wonit.chainone.backend.domain.loan.dto.response.LoanDetailResponse;
import wonit.chainone.backend.domain.loan.service.EmployeeLoanApprovalService;
import wonit.chainone.backend.domain.loan.service.EmployeeLoanHoldService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;

@RestController
@RequestMapping("/api/v1/employees/loans")
@RequiredArgsConstructor
@Tag(name = "여신 대출 승인 API")
public class EmployeeLoanApprovalController {
    private final EmployeeLoanApprovalService approvalService;
    private final EmployeeLoanHoldService holdService;

    @PostMapping("/{id}/hold")
    @Operation(summary = "대출 보류", description = "승인 대기 중인 신청을 사유와 함께 보류합니다. 보류한 대출도 나중에 승인할 수 있습니다.")
    public ApiResponse<LoanDetailResponse> hold(
            @PathVariable Long id,
            @Valid @RequestBody LoanHoldRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("대출을 보류했습니다.", holdService.hold(id, request.reason(), jwt));
    }

    @PostMapping("/{id}/approve")
    @Operation(summary = "대출 승인·실행",
            description = "승인 대기·보류 중인 생산자금 대출을 승인하면 바로 실행합니다. 한도 사용액에 대출 금액을 더하고 처리 기록을 남깁니다.")
    public ApiResponse<LoanApprovalResponse> approve(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("대출을 승인했습니다.", approvalService.approve(id, jwt));
    }
}
