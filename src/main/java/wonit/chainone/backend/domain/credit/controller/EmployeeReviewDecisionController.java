package wonit.chainone.backend.domain.credit.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.credit.enums.ReviewResult;
import wonit.chainone.backend.domain.credit.service.EmployeeReviewDecisionService;
import wonit.chainone.backend.domain.credit.service.EmployeeReviewDecisionService.DecisionResult;
import wonit.chainone.backend.global.apiPayload.ApiResponse;

@RestController
@RequestMapping("/api/v1/employees/review")
@RequiredArgsConstructor
@Tag(name = "한도 심사 판정·신보 전송 API")
public class EmployeeReviewDecisionController {
    private final EmployeeReviewDecisionService decisionService;

    public record DecisionRequest(@NotNull ReviewResult result, @Size(max = 500) String reason) {
    }

    @PostMapping("/applications/{applicationId}/decision")
    @Operation(summary = "심사 판정 확정",
            description = "PASS는 신보 결과 대기, EXCLUDE는 은행 심사 제외가 됩니다. 시스템 판정과 다르게 확정하려면 사유가 필요합니다.")
    public ApiResponse<DecisionResult> decide(
            @PathVariable Long applicationId,
            @Valid @RequestBody DecisionRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("심사 판정을 확정했습니다.",
                decisionService.decide(applicationId, request.result(), request.reason(), jwt));
    }

    @PostMapping("/applications/{applicationId}/guarantee-submission")
    @Operation(summary = "신용보증기금에 자료 보내기", description = "은행 심사 중인 신청을 신보 결과 대기로 바꿉니다.")
    public ApiResponse<DecisionResult> sendToGuarantee(
            @PathVariable Long applicationId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("신용보증기금에 자료를 보냈습니다.",
                decisionService.sendToGuarantee(applicationId, jwt));
    }

}
