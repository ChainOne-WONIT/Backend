package wonit.chainone.backend.domain.order.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import wonit.chainone.backend.domain.order.dto.request.OrderRegistrationRequest;
import wonit.chainone.backend.domain.order.dto.response.OrderRegistrationResponse;
import wonit.chainone.backend.domain.order.service.OrderRegistrationService;
import wonit.chainone.backend.domain.order.service.OrderAcceptanceService;
import wonit.chainone.backend.domain.order.dto.response.OrderAcceptanceResponse;
import wonit.chainone.backend.domain.order.service.OrderDeliveryService;
import wonit.chainone.backend.domain.order.dto.response.DeliveryRegistrationResponse;
import wonit.chainone.backend.domain.order.dto.response.ReceiptConfirmationResponse;
import wonit.chainone.backend.domain.order.dto.response.PaymentRegistrationResponse;
import wonit.chainone.backend.domain.order.dto.response.PaymentConfirmationResponse;
import wonit.chainone.backend.domain.order.dto.response.PaymentNotReceivedResponse;
import wonit.chainone.backend.domain.order.service.OrderPaymentService;
import wonit.chainone.backend.domain.order.service.OrderDecisionService;
import wonit.chainone.backend.domain.order.dto.response.OrderStatusResponse;
import wonit.chainone.backend.global.code.GeneralSuccessCode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import wonit.chainone.backend.domain.order.dto.response.OrderDetailResponse;
import wonit.chainone.backend.domain.order.dto.response.OrderSummaryResponse;
import wonit.chainone.backend.domain.order.service.OrderQueryService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@RestController
@RequestMapping("/api/v1/companies/orders")
@RequiredArgsConstructor
@Tag(name = "기업 발주 API")
public class OrderQueryController {
    private static final String COMPANY_SUBJECT_PREFIX = "COMPANY:";
    private final OrderQueryService orderQueryService;
    private final OrderRegistrationService orderRegistrationService;
    private final OrderAcceptanceService orderAcceptanceService;
    private final OrderDeliveryService orderDeliveryService;
    private final OrderPaymentService orderPaymentService;
    private final OrderDecisionService orderDecisionService;

    @PostMapping("/{orderId}/cancel")
    @Operation(summary = "낸 발주 취소", description = "구매 기업이 수락 대기 상태인 발주를 취소합니다.")
    public ApiResponse<OrderStatusResponse> cancel(
            @AuthenticationPrincipal Jwt jwt, @PathVariable("orderId") Long orderId) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                orderDecisionService.cancel(companyId(jwt), orderId));
    }

    @PostMapping("/{orderId}/reject")
    @Operation(summary = "받은 발주 반려", description = "공급 기업이 수락 대기 상태인 발주를 반려합니다.")
    public ApiResponse<OrderStatusResponse> reject(
            @AuthenticationPrincipal Jwt jwt, @PathVariable("orderId") Long orderId) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                orderDecisionService.reject(companyId(jwt), orderId));
    }

    @PostMapping("/{orderId}/payments/confirm")
    @Operation(summary = "입금 확인", description = "공급 기업이 입금을 확인합니다. 미상환 대출은 자동 상환 서비스 연계가 필요합니다.")
    public ApiResponse<PaymentConfirmationResponse> confirmPayment(
            @AuthenticationPrincipal Jwt jwt, @PathVariable("orderId") Long orderId) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                orderPaymentService.confirmPayment(companyId(jwt), orderId));
    }

    @PostMapping("/{orderId}/payments/not-received")
    @Operation(summary = "미입금 신고", description = "공급 기업이 미입금을 기록합니다. 경보 점수는 AI 배치가 계산합니다.")
    public ApiResponse<PaymentNotReceivedResponse> reportNotReceived(
            @AuthenticationPrincipal Jwt jwt, @PathVariable("orderId") Long orderId) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                orderPaymentService.reportNotReceived(companyId(jwt), orderId));
    }

    @PostMapping("/{orderId}/payments")
    @Operation(summary = "대금 지급 등록", description = "구매 기업이 수령 확인된 발주의 전액 지급을 등록합니다.")
    public ApiResponse<PaymentRegistrationResponse> registerPayment(
            @AuthenticationPrincipal Jwt jwt, @PathVariable("orderId") Long orderId) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                orderPaymentService.registerPayment(companyId(jwt), orderId));
    }

    @PostMapping("/{orderId}/deliveries")
    @Operation(summary = "납품 등록", description = "공급 기업이 수락된 발주의 납품을 오늘 날짜로 등록합니다.")
    public ApiResponse<DeliveryRegistrationResponse> registerDelivery(
            @AuthenticationPrincipal Jwt jwt, @PathVariable("orderId") Long orderId) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                orderDeliveryService.registerDelivery(companyId(jwt), orderId));
    }

    @PostMapping("/{orderId}/deliveries/confirm")
    @Operation(summary = "수령 확인", description = "구매 기업이 납품된 발주의 수령을 확인합니다.")
    public ApiResponse<ReceiptConfirmationResponse> confirmReceipt(
            @AuthenticationPrincipal Jwt jwt, @PathVariable("orderId") Long orderId) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                orderDeliveryService.confirmReceipt(companyId(jwt), orderId));
    }

    @PostMapping("/{orderId}/accept")
    @Operation(summary = "받은 발주 수락", description = "공급 기업이 수락 대기 상태인 발주를 수락합니다.")
    public ApiResponse<OrderAcceptanceResponse> accept(
            @AuthenticationPrincipal Jwt jwt, @PathVariable("orderId") Long orderId) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                orderAcceptanceService.accept(companyId(jwt), orderId));
    }

    @PostMapping
    @Operation(summary = "발주 등록", description = "로그인 기업을 구매자로 지정하고 수락 대기 상태로 등록합니다.")
    public ApiResponse<OrderRegistrationResponse> register(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody OrderRegistrationRequest request) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                orderRegistrationService.register(companyId(jwt), request));
    }

    @GetMapping
    @Operation(summary = "내 발주 목록 조회", description = "전체, 받은 발주, 낸 발주, 할 일을 조회합니다.")
    public ApiResponse<List<OrderSummaryResponse>> findOrders(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "direction", required = false) String direction,
            @RequestParam(name = "todo", defaultValue = "false") boolean todo,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size
    ) {
        return ApiResponse.onSuccess("발주 목록을 조회했습니다.",
                orderQueryService.findOrders(companyId(jwt), direction, todo, page, size));
    }

    @GetMapping("/{orderId}")
    @Operation(summary = "내 발주 상세 조회", description = "구매기업 또는 공급기업으로 참여한 발주를 조회합니다.")
    public ApiResponse<OrderDetailResponse> findOrder(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("orderId") Long orderId
    ) {
        return ApiResponse.onSuccess("발주 상세를 조회했습니다.", orderQueryService.findOrder(companyId(jwt), orderId));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> invalidParameter() {
        return ResponseEntity.badRequest().body(ApiResponse.onFailure(GeneralErrorCode.INVALID_PARAMETER, null));
    }

    private Long companyId(Jwt jwt) {
        if (jwt == null) {
            throw new GeneralException(AuthErrorCode.TOKEN_INVALID);
        }
        if (!"COMPANY".equals(jwt.getClaimAsString("accountType")) || !"COMPANY".equals(jwt.getClaimAsString("role"))) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
        String subject = jwt.getSubject();
        if (subject == null || !subject.startsWith(COMPANY_SUBJECT_PREFIX)) {
            throw new GeneralException(AuthErrorCode.TOKEN_INVALID);
        }
        try {
            long companyId = Long.parseLong(subject.substring(COMPANY_SUBJECT_PREFIX.length()));
            if (companyId > 0) {
                return companyId;
            }
        } catch (NumberFormatException e) {
            throw new GeneralException(AuthErrorCode.TOKEN_INVALID);
        }
        throw new GeneralException(AuthErrorCode.TOKEN_INVALID);
    }
}
