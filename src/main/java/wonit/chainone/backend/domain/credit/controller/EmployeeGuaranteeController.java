package wonit.chainone.backend.domain.credit.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.credit.dto.request.GuaranteeResultRequest;
import wonit.chainone.backend.domain.credit.dto.response.GuaranteeResultResponse;
import wonit.chainone.backend.domain.credit.service.GuaranteeResultService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;

@RestController
@RequestMapping("/api/v1/employees/limit-applications")
@RequiredArgsConstructor
@Tag(name = "심사 신보 결과 API")
public class EmployeeGuaranteeController {
    private final GuaranteeResultService guaranteeResultService;

    @PostMapping("/{id}/guarantee")
    @Operation(summary = "신보 승인 결과 입력",
            description = "신보 심사 중(PENDING_GUARANTEE)인 한도 신청에 결과를 입력합니다. 승인이면 업체별 한도가 생깁니다. 심사역(REVIEWER)만 사용할 수 있습니다.")
    public ApiResponse<GuaranteeResultResponse> recordGuaranteeResult(
            @PathVariable Long id,
            @Valid @RequestBody GuaranteeResultRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("신보 심사 결과를 입력했습니다.", guaranteeResultService.record(id, request, jwt));
    }
}
