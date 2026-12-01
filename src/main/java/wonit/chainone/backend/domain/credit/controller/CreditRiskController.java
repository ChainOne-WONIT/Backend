package wonit.chainone.backend.domain.credit.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.credit.dto.response.CreditRiskResponse;
import wonit.chainone.backend.domain.credit.service.CreditRiskService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@RestController
@RequestMapping("/api/v1/companies/me")
@RequiredArgsConstructor
@Tag(name = "신용위험 평가 API")
public class CreditRiskController {
    private static final String COMPANY = "COMPANY";

    private final CreditRiskService creditRiskService;

    @GetMapping("/credit-risk")
    @Operation(summary = "내 신용위험 평가 조회",
            description = "로그인한 기업 본인의 위험 점수, 판정, 추정 부실확률, 평가 근거를 조회합니다. 거래처의 평가는 볼 수 없습니다.")
    public ApiResponse<CreditRiskResponse> getMyCreditRisk(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("신용위험 평가를 조회했습니다.", creditRiskService.getCreditRisk(companyId(jwt)));
    }

    // 토큰 subject 형식: "COMPANY:{companyId}" (JwtTokenProvider 참고)
    private static Long companyId(Jwt jwt) {
        String subject = jwt.getSubject();
        if (!COMPANY.equals(jwt.getClaimAsString("accountType"))
                || subject == null || !subject.startsWith(COMPANY + ":")) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
        try {
            return Long.valueOf(subject.substring(COMPANY.length() + 1));
        } catch (NumberFormatException e) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
    }
}
