package wonit.chainone.backend.domain.company.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.company.dto.response.CompanyAlertResponse;
import wonit.chainone.backend.domain.company.service.CompanyAlertService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.security.CurrentCompany;

@RestController
@RequestMapping("/api/v1/companies/alerts")
@RequiredArgsConstructor
@Tag(name = "기업 경보 API")
public class CompanyAlertController {
    private final CompanyAlertService alertService;

    @GetMapping
    @Operation(summary = "거래처 경보 조회",
            description = "나와 발주를 주고받은 거래 상대의 현재 경보와 최근 30일 안에 해제된 경보를 조회합니다. "
                    + "근거는 상대가 동의한 범위만 보여주고, 나에게 미치는 영향은 현재 경보에만 내 진행 중인 발주로 계산합니다.")
    public ApiResponse<CompanyAlertResponse> alerts(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("거래처 경보를 조회했습니다.", alertService.alerts(CurrentCompany.id(jwt)));
    }
}
