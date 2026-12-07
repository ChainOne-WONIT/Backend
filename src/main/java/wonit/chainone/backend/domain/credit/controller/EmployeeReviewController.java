package wonit.chainone.backend.domain.credit.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.credit.dto.request.ReviewViewRequest;
import wonit.chainone.backend.domain.credit.dto.response.ReviewApplicationDetailResponse;
import wonit.chainone.backend.domain.credit.dto.response.ReviewApplicationPageResponse;
import wonit.chainone.backend.domain.credit.dto.response.ReviewDashboardResponse;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.enums.ReviewStatusGroup;
import wonit.chainone.backend.domain.credit.service.EmployeeReviewService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;

@RestController
@RequestMapping("/api/v1/employees/review")
@RequiredArgsConstructor
@Validated
@Tag(name = "행원 한도 심사 조회 API")
public class EmployeeReviewController {
    private final EmployeeReviewService reviewService;

    @GetMapping("/dashboard")
    @Operation(summary = "심사 대시보드 조회")
    public ApiResponse<ReviewDashboardResponse> dashboard(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String companyName,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("심사 대시보드를 조회했습니다.",
                reviewService.dashboard(from, to, companyName, jwt));
    }

    @GetMapping("/applications")
    @Operation(summary = "한도 신청 심사 목록 조회")
    public ApiResponse<ReviewApplicationPageResponse> applications(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String companyName,
            @RequestParam(required = false) LimitApplicationStatus status,
            @RequestParam(required = false) ReviewStatusGroup group,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("성공적으로 처리되었습니다.",
                reviewService.applications(from, to, companyName, status, group, page, size, jwt));
    }

    @PostMapping("/applications/{applicationId}/view")
    @Operation(summary = "조회 사유 기록 및 한도 신청 상세 조회")
    public ApiResponse<ReviewApplicationDetailResponse> viewApplication(
            @PathVariable Long applicationId,
            @Valid @RequestBody ReviewViewRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("성공적으로 처리되었습니다.",
                reviewService.viewApplication(applicationId, request, jwt));
    }
}
