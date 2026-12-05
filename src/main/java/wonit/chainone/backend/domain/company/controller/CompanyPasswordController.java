package wonit.chainone.backend.domain.company.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.company.dto.request.PasswordChangeRequest;
import wonit.chainone.backend.domain.company.service.CompanyPasswordService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@RestController
@RequestMapping("/api/v1/companies")
@RequiredArgsConstructor
@Tag(name = "기업 비밀번호 API")
public class CompanyPasswordController {
    private static final String COMPANY = "COMPANY";

    private final CompanyPasswordService companyPasswordService;

    @PatchMapping("/password")
    @Operation(summary = "비밀번호 변경", description = "로그인한 기업의 비밀번호를 현재 비밀번호 확인 후 바꿉니다.")
    public ApiResponse<Void> changePassword(@AuthenticationPrincipal Jwt jwt,
                                            @Valid @RequestBody PasswordChangeRequest request) {
        companyPasswordService.changePassword(companyId(jwt), request.currentPassword(), request.newPassword());
        return ApiResponse.onSuccess("성공적으로 처리되었습니다.");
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
