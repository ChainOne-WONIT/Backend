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
import wonit.chainone.backend.domain.company.dto.request.SignupRejectionRequest;
import wonit.chainone.backend.domain.company.dto.response.SignupApplicationDetailResponse;
import wonit.chainone.backend.domain.company.dto.response.SignupApplicationSummaryResponse;
import wonit.chainone.backend.domain.company.dto.response.SignupApprovalResponse;
import wonit.chainone.backend.domain.company.dto.response.SignupRejectionResponse;
import wonit.chainone.backend.domain.company.service.EmployeeCompanySignupService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.code.GeneralSuccessCode;

@RestController
@RequestMapping("/api/v1/employees/companies")
@RequiredArgsConstructor
@Tag(name = "은행 운영 - 기업 가입 신청")
public class EmployeeCompanySignupController {
    private final EmployeeCompanySignupService signupService;

    @GetMapping("/signups")
    @Operation(summary = "가입 신청 목록 조회", description = "ADMIN 전용. 상태는 쉼표로 여러 개 지정할 수 있습니다.")
    public ApiResponse<List<SignupApplicationSummaryResponse>> findSignups(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "companyName", defaultValue = "") String companyName) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                signupService.findSignups(jwt, status, companyName));
    }

    @GetMapping("/{companyId}/signup")
    @Operation(summary = "가입 신청 상세 조회", description = "ADMIN 전용. reason은 가입 심사, 고객 문의 대응, 사후 점검 중 하나입니다. notifications는 null입니다.")
    public ApiResponse<SignupApplicationDetailResponse> findSignup(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("companyId") Long companyId,
            @RequestParam(name = "reason", required = false) String reason) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                signupService.findSignup(jwt, companyId, reason));
    }

    @PostMapping("/{companyId}/approve")
    @Operation(summary = "기업 가입 승인", description = "ADMIN이 승인 대기 중인 가입 신청을 승인합니다. 결정 이력 필드는 null입니다.")
    public ApiResponse<SignupApprovalResponse> approveSignup(
            @AuthenticationPrincipal Jwt jwt, @PathVariable("companyId") Long companyId) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(), signupService.approveSignup(jwt, companyId));
    }

    @PostMapping("/{companyId}/reject")
    @Operation(summary = "기업 가입 반려", description = "ADMIN이 승인 대기 중인 가입 신청을 반려합니다. 사유는 필수 입력이며 저장하지 않습니다.")
    public ApiResponse<SignupRejectionResponse> rejectSignup(
            @AuthenticationPrincipal Jwt jwt, @PathVariable("companyId") Long companyId,
            @Valid @RequestBody SignupRejectionRequest request) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                signupService.rejectSignup(jwt, companyId, request.reason()));
    }
}
