package wonit.chainone.backend.domain.company.controller;

import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.company.dto.response.CounterpartyResponse;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.code.GeneralSuccessCode;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@RestController
@RequiredArgsConstructor
public class CounterpartyController {
    private final CompanyRepository companyRepository;

    @Operation(summary = "발주 가능 기업 목록 조회")
    @GetMapping("/api/v1/companies/counterparties")
    public ApiResponse<List<CounterpartyResponse>> findCounterparties(@AuthenticationPrincipal Jwt jwt) {
        if (!"COMPANY".equals(jwt.getClaimAsString("accountType"))
                || !"COMPANY".equals(jwt.getClaimAsString("role"))) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
        String subject = jwt.getSubject();
        if (subject == null || !subject.matches("COMPANY:[1-9][0-9]*")) {
            throw new GeneralException(AuthErrorCode.TOKEN_INVALID);
        }
        long companyId;
        try {
            companyId = Long.parseLong(subject.substring("COMPANY:".length()));
        } catch (NumberFormatException e) {
            throw new GeneralException(AuthErrorCode.TOKEN_INVALID);
        }
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                companyRepository.findCounterparties(companyId, CompanyStatus.APPROVED));
    }
}
