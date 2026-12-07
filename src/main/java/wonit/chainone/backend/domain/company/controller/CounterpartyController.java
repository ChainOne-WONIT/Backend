package wonit.chainone.backend.domain.company.controller;

import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.company.dto.response.CounterpartyResponse;
import wonit.chainone.backend.domain.company.dto.response.PublicCompanyResponse;
import wonit.chainone.backend.domain.company.dto.response.PublicCompanyDetailResponse;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.code.GeneralSuccessCode;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@RestController
@RequiredArgsConstructor
public class CounterpartyController {
    private final CompanyRepository companyRepository;
    private final OrderRepository orderRepository;

    @Operation(summary = "발주 가능 기업 목록 조회")
    @GetMapping("/api/v1/companies/counterparties")
    public ApiResponse<List<CounterpartyResponse>> findCounterparties(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                companyRepository.findCounterparties(companyId(jwt), CompanyStatus.APPROVED));
    }

    @Operation(summary = "기업 공개 정보 검색")
    @GetMapping("/api/v1/companies/counterparties/search")
    public ApiResponse<List<PublicCompanyResponse>> searchCompanies(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "query", defaultValue = "") String query) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                companyRepository.searchCompanies(companyId(jwt), CompanyStatus.APPROVED, query.strip()));
    }

    @Operation(summary = "기업 공개 정보 상세 조회")
    @GetMapping("/api/v1/companies/counterparties/{companyId:-?[0-9]+}")
    public ApiResponse<PublicCompanyDetailResponse> findPublicDetail(@AuthenticationPrincipal Jwt jwt,
            @PathVariable("companyId") Long targetId) {
        var detail = companyRepository.findPublicDetail(targetId, companyId(jwt), CompanyStatus.APPROVED)
                .orElseThrow(() -> new GeneralException(GeneralErrorCode.USER_NOT_FOUND));
        long viewerId = companyId(jwt);
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                new PublicCompanyDetailResponse(detail.company(),
                        orderRepository.countByBuyerIdAndSupplierId(targetId, viewerId),
                        orderRepository.countByBuyerIdAndSupplierId(viewerId, targetId)));
    }

    private long companyId(Jwt jwt) {
        if (!"COMPANY".equals(jwt.getClaimAsString("accountType"))
                || !"COMPANY".equals(jwt.getClaimAsString("role"))) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
        String subject = jwt.getSubject();
        if (subject == null || !subject.matches("COMPANY:[1-9][0-9]*")) {
            throw new GeneralException(AuthErrorCode.TOKEN_INVALID);
        }
        try {
            return Long.parseLong(subject.substring("COMPANY:".length()));
        } catch (NumberFormatException e) {
            throw new GeneralException(AuthErrorCode.TOKEN_INVALID);
        }
    }
}
