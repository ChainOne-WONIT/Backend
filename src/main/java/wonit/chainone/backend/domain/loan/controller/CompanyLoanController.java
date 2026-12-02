package wonit.chainone.backend.domain.loan.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.loan.dto.request.LoanApplyRequest;
import wonit.chainone.backend.domain.loan.dto.response.CompanyLoanResponse;
import wonit.chainone.backend.domain.loan.dto.response.LoanApplyResponse;
import wonit.chainone.backend.domain.loan.service.CompanyLoanService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.security.CurrentCompany;

@RestController
@RequestMapping("/api/v1/companies/loans")
@RequiredArgsConstructor
@Tag(name = "기업 생산자금 API")
public class CompanyLoanController {
    private final CompanyLoanService loanService;

    @PostMapping
    @Operation(summary = "생산자금 신청",
            description = "수락된 받은 발주를 근거로 발주금액의 80%까지, 발주처 한도 잔액 안에서 신청합니다. 여신 담당자 승인 전까지 승인 대기(REQUESTED)입니다.")
    public ApiResponse<LoanApplyResponse> apply(
            @Valid @RequestBody LoanApplyRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("생산자금을 신청했습니다.",
                loanService.apply(CurrentCompany.id(jwt), request.orderId()));
    }

    @GetMapping
    @Operation(summary = "내 대출 현황 조회")
    public ApiResponse<List<CompanyLoanResponse>> myLoans(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("대출 현황을 조회했습니다.", loanService.myLoans(CurrentCompany.id(jwt)));
    }
}
