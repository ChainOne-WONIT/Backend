package wonit.chainone.backend.global.security;

import org.springframework.security.oauth2.jwt.Jwt;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

// 기업 토큰에서 기업 ID를 꺼낸다. 토큰 subject 형식: "COMPANY:{companyId}" (JwtTokenProvider 참고)
public final class CurrentCompany {
    private static final String COMPANY = "COMPANY";

    private CurrentCompany() {
    }

    public static Long id(Jwt jwt) {
        if (jwt == null || !COMPANY.equals(jwt.getClaimAsString("accountType"))) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
        String subject = jwt.getSubject();
        if (subject == null || !subject.matches("COMPANY:[1-9][0-9]*")) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
        try {
            return Long.valueOf(subject.substring(COMPANY.length() + 1));
        } catch (NumberFormatException e) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
    }
}
