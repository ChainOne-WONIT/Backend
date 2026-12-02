package wonit.chainone.backend.domain.credit.controller;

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
import wonit.chainone.backend.domain.credit.dto.request.LimitApplyRequest;
import wonit.chainone.backend.domain.credit.dto.response.CompanyGradeResponse;
import wonit.chainone.backend.domain.credit.dto.response.CompanyLimitResponse;
import wonit.chainone.backend.domain.credit.dto.response.LimitApplyResponse;
import wonit.chainone.backend.domain.credit.service.CompanyGradeService;
import wonit.chainone.backend.domain.credit.service.CompanyLimitService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.security.CurrentCompany;

@RestController
@RequestMapping("/api/v1/companies")
@RequiredArgsConstructor
@Tag(name = "기업 한도·등급 API")
public class CompanyCreditController {
    private final CompanyLimitService limitService;
    private final CompanyGradeService gradeService;

    @GetMapping("/limit-applications")
    @Operation(summary = "내 한도 조회",
            description = "거래 상대(발주처)별 한도. 승인 한도, 심사 중 신청, 수락된 발주만 있는 상대(NONE)까지 보여줍니다.")
    public ApiResponse<List<CompanyLimitResponse>> myLimits(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("한도 현황을 조회했습니다.", limitService.myLimits(CurrentCompany.id(jwt)));
    }

    @PostMapping("/limit-applications")
    @Operation(summary = "한도 신청",
            description = "수락된 발주가 있는 거래 상대에게 한도를 신청합니다. 한도 신청 약관(term_type = LIMIT_APPLICATION) 중 필수 약관에 모두 동의해야 합니다.")
    public ApiResponse<LimitApplyResponse> apply(
            @Valid @RequestBody LimitApplyRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("한도를 신청했습니다.", limitService.apply(CurrentCompany.id(jwt), request));
    }

    @GetMapping("/grade")
    @Operation(summary = "내 등급 조회", description = "내 기업의 최신 등급. 거래처에는 보이지 않습니다.")
    public ApiResponse<CompanyGradeResponse> myGrade(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("등급을 조회했습니다.", gradeService.myGrade(CurrentCompany.id(jwt)));
    }
}
