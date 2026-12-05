package wonit.chainone.backend.domain.company.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.company.dto.response.CompanyMeResponse;
import wonit.chainone.backend.domain.company.service.CompanyMeService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@RestController
@RequestMapping("/api/v1/companies/me")
@RequiredArgsConstructor
@Tag(name = "내 기업 정보 API")
public class CompanyMeController {
    private static final String COMPANY = "COMPANY";

    private final CompanyMeService companyMeService;

    @GetMapping
    @Operation(summary = "내 기업 정보 조회",
            description = "로그인한 기업의 기업 정보, 정보 제공 동의, 계정 정보를 조회합니다. 기업 정보는 조회만 할 수 있습니다.")
    public ApiResponse<CompanyMeResponse> getMe(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("성공적으로 처리되었습니다.", companyMeService.getMe(companyId(jwt)));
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
