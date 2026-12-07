package wonit.chainone.backend.domain.company.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.company.dto.request.AlertActionRequest;
import wonit.chainone.backend.domain.company.dto.request.CompanyEventRequest;
import wonit.chainone.backend.domain.company.dto.response.AlertActionResponse;
import wonit.chainone.backend.domain.company.dto.response.CompanyEventResponse;
import wonit.chainone.backend.domain.company.dto.response.CounterpartyResponse;
import wonit.chainone.backend.domain.company.service.AlertActionService;
import wonit.chainone.backend.domain.company.dto.response.RiskAlertResponses.RiskAlertDetail;
import wonit.chainone.backend.domain.company.dto.response.RiskAlertResponses.RiskAlertList;
import wonit.chainone.backend.domain.company.service.CompanyEventService;
import wonit.chainone.backend.domain.company.service.EmployeeRiskAlertService;
import wonit.chainone.backend.domain.loan.dto.request.LoanRejectRequest;
import wonit.chainone.backend.domain.loan.dto.response.LoanRejectResponse;
import wonit.chainone.backend.domain.loan.service.EmployeeLoanRejectService;
import wonit.chainone.backend.domain.order.dto.response.PaymentDelayResponse;
import wonit.chainone.backend.domain.order.enums.ReceiptStatus;
import wonit.chainone.backend.domain.order.service.PaymentDelayService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;

@RestController
@RequestMapping("/api/v1/employees")
@RequiredArgsConstructor
@Tag(name = "여신 이벤트·지급 지연·경보 조치·대출 거절 API")
public class EmployeeLoanMonitoringController {
    private final CompanyEventService eventService;
    private final PaymentDelayService paymentDelayService;
    private final AlertActionService alertActionService;
    private final EmployeeLoanRejectService loanRejectService;
    private final EmployeeRiskAlertService riskAlertService;

    @GetMapping("/company-events")
    @Operation(summary = "이벤트 신호 목록 조회", description = "최근 순. 취소된 이벤트도 포함합니다.")
    public ApiResponse<List<CompanyEventResponse>> events(
            @RequestParam(required = false) String companyName,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("이벤트 신호 목록을 조회했습니다.", eventService.events(companyName, jwt));
    }

    @GetMapping("/company-events/companies")
    @Operation(summary = "이벤트 등록 기업 검색",
            description = "가입 승인된 기업을 기업명 또는 사업자번호 일부로 찾습니다. 기업명 순 최대 20곳.")
    public ApiResponse<List<CounterpartyResponse>> eventCompanies(
            @RequestParam(required = false) String keyword,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("이벤트 등록 기업을 조회했습니다.", eventService.searchCompanies(keyword, jwt));
    }

    @PostMapping("/company-events")
    @Operation(summary = "이벤트 신호 등록",
            description = "부도·회생 신청·휴업·폐업은 바로 경보, 체납·신용등급 하락은 경보 점수에 이벤트 가중치를 더합니다.")
    public ApiResponse<CompanyEventResponse> registerEvent(
            @Valid @RequestBody CompanyEventRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("이벤트 신호를 등록했습니다.", eventService.register(request, jwt));
    }

    @GetMapping("/alerts")
    @Operation(summary = "리스크 경보 목록", description = "진행 중인 경보(관심 이상). 신호·조치·전이 계산과 운영 기준값을 함께 내려줍니다.")
    public ApiResponse<RiskAlertList> alerts(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("리스크 경보 목록을 조회했습니다.", riskAlertService.alerts(jwt));
    }

    @GetMapping("/alerts/{id}")
    @Operation(summary = "경보 상세", description = "조회 사유(승인 심사, 사후관리, 고객 문의 대응)와 함께 조회 기록을 남깁니다.")
    public ApiResponse<RiskAlertDetail> alert(
            @PathVariable Long id,
            @RequestParam String reason,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("경보 상세를 조회했습니다.", riskAlertService.detail(id, reason, jwt));
    }

    @GetMapping("/orders/payments")
    @Operation(summary = "대금 지급 목록 조회", description = "지급 지연 화면(L0240)은 receiptStatus=NOT_RECEIVED로 부릅니다.")
    public ApiResponse<List<PaymentDelayResponse>> payments(
            @RequestParam(required = false) ReceiptStatus receiptStatus,
            @RequestParam(required = false) String companyName,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("대금 지급 목록을 조회했습니다.",
                paymentDelayService.payments(receiptStatus, companyName, jwt));
    }

    @PostMapping("/alerts/{id}/actions")
    @Operation(summary = "경보 조치 기록", description = "조치 종류: 관찰 강화, 거래처 통지, 담당자 면담, 조치 완료")
    public ApiResponse<AlertActionResponse> recordAlertAction(
            @PathVariable Long id,
            @Valid @RequestBody AlertActionRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("경보 조치를 기록했습니다.",
                alertActionService.record(id, request.actionType(), jwt));
    }

    @PostMapping("/loans/{id}/reject")
    @Operation(summary = "대출 거절", description = "심사 대기 중인 생산자금 신청을 사유와 함께 거절합니다.")
    public ApiResponse<LoanRejectResponse> rejectLoan(
            @PathVariable Long id,
            @Valid @RequestBody LoanRejectRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("대출을 거절했습니다.",
                loanRejectService.reject(id, request.reviewReason(), jwt));
    }
}
