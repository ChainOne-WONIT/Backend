package wonit.chainone.backend.domain.loan.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.CorpLimit;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.Fund;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.MyInfo;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.OrderLoanStatus;
import wonit.chainone.backend.domain.loan.service.CompanyFundService;
import wonit.chainone.backend.domain.loan.service.CompanyMeService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.security.CurrentCompany;

@RestController
@RequestMapping("/api/v1/companies")
@RequiredArgsConstructor
@Tag(name = "기업 생산자금·내 정보 API")
public class CompanyFundController {
    private final CompanyFundService fundService;
    private final CompanyMeService meService;

    public record LoanAmountRequest(@NotNull @Positive BigDecimal amount) {
    }

    public record ConsentRequest(@NotNull Boolean agreed) {
    }

    @GetMapping("/fund")
    @Operation(summary = "생산자금 현황", description = "기업 한도(승인·사용 금액), 등급, 신청할 수 있는 발주(발주금액 80%와 기업 한도 잔액 중 작은 금액), 대출 목록")
    public ApiResponse<Fund> fund(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("생산자금 현황을 조회했습니다.", fundService.fund(CurrentCompany.id(jwt)));
    }

    @PostMapping("/limit-applications")
    @Operation(summary = "기업 한도 신청", description = "받은 발주의 발주처마다 한도 신청을 만들어 은행 심사로 보냅니다.")
    public ApiResponse<CorpLimit> apply(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("기업 한도를 신청했습니다.", fundService.apply(CurrentCompany.id(jwt)));
    }

    @PostMapping("/limit-applications/reapply")
    @Operation(summary = "기업 한도 재신청", description = "심사가 끝난 뒤 지금 발주 데이터로 다시 심사를 받습니다. 그동안 이전 한도는 그대로 씁니다.")
    public ApiResponse<CorpLimit> reapply(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("기업 한도를 재신청했습니다.", fundService.reapply(CurrentCompany.id(jwt)));
    }

    @GetMapping("/orders/{orderId}/loan")
    @Operation(summary = "발주의 생산자금", description = "받은 발주의 대출과 지금 신청할 수 있는 금액. 보낸 발주면 둘 다 null입니다.")
    public ApiResponse<OrderLoanStatus> orderLoan(@PathVariable Long orderId, @AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("발주의 생산자금을 조회했습니다.",
                fundService.orderLoan(CurrentCompany.id(jwt), orderId));
    }

    @PostMapping("/orders/{orderId}/loans")
    @Operation(summary = "생산자금 신청", description = "발주금액의 80%와 그 발주처 거래용 한도 잔액 안에서 신청합니다. 은행 승인 뒤 실행됩니다.")
    public ApiResponse<OrderLoanStatus> requestLoan(
            @PathVariable Long orderId,
            @Valid @RequestBody LoanAmountRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("생산자금을 신청했습니다.",
                fundService.requestLoan(CurrentCompany.id(jwt), orderId, request.amount()));
    }

    @PostMapping("/loans/{loanId}/increase")
    @Operation(summary = "생산자금 추가 실행", description = "실행 중인 대출에 남은 대출 가능 금액 안에서 더 빌립니다.")
    public ApiResponse<OrderLoanStatus> increaseLoan(
            @PathVariable Long loanId,
            @Valid @RequestBody LoanAmountRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("생산자금을 추가 실행했습니다.",
                fundService.increaseLoan(CurrentCompany.id(jwt), loanId, request.amount()));
    }

    @GetMapping("/me")
    @Operation(summary = "내 정보", description = "회사 정보, 약관 동의, 계정")
    public ApiResponse<MyInfo> me(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("내 정보를 조회했습니다.", meService.me(CurrentCompany.id(jwt)));
    }

    @PatchMapping("/me/consents/{termId}")
    @Operation(summary = "선택 동의 변경", description = "필수 약관은 바꿀 수 없습니다.")
    public ApiResponse<MyInfo> updateConsent(
            @PathVariable Long termId,
            @Valid @RequestBody ConsentRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("동의 설정을 바꿨습니다.",
                meService.updateConsent(CurrentCompany.id(jwt), termId, request.agreed()));
    }
}
