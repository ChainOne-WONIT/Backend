package wonit.chainone.backend.domain.term.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.term.dto.request.TermConsentUpdateRequest;
import wonit.chainone.backend.domain.term.dto.response.TermConsentResponse;
import wonit.chainone.backend.domain.term.service.CompanyTermService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@RestController
@RequestMapping("/api/v1/companies/terms")
@RequiredArgsConstructor
@Tag(name = "약관 동의 API")
public class CompanyTermController {
    private static final String COMPANY = "COMPANY";

    private final CompanyTermService companyTermService;

    @PatchMapping("/{id}")
    @Operation(summary = "약관 동의 변경",
            description = "선택 약관(금융거래정보 제공, 신용정보 제공)을 철회하거나 다시 동의합니다. 필수 약관은 바꿀 수 없습니다.")
    public ApiResponse<TermConsentResponse> changeConsent(@AuthenticationPrincipal Jwt jwt,
                                                          @PathVariable("id") Long termId,
                                                          @Valid @RequestBody TermConsentUpdateRequest request) {
        return ApiResponse.onSuccess("성공적으로 처리되었습니다.",
                companyTermService.changeConsent(companyId(jwt), termId, request.agreed()));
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
