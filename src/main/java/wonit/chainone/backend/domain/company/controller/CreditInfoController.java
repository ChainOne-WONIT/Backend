package wonit.chainone.backend.domain.company.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.company.dto.response.CreditInfoResponse;
import wonit.chainone.backend.domain.company.service.CreditInfoService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.code.GeneralSuccessCode;

@RestController
@RequestMapping("/api/v1/credit-infos")
@RequiredArgsConstructor
@Tag(name = "기업 심사 정보 API")
public class CreditInfoController {
    private final CreditInfoService creditInfoService;

    @GetMapping
    @Operation(summary = "[R0310] 기업 심사 정보 목록",
            description = "기업마다 가장 최근의 심사 정보와 최신 등급을 조회합니다. 심사 역할(REVIEWER)만 호출할 수 있습니다.")
    public ApiResponse<List<CreditInfoResponse>> getCreditInfos(
            @Parameter(description = "기업 이름에 포함된 글자")
            @RequestParam(required = false) String companyName,
            @Parameter(description = "등급: STABLE / WATCH / EXCLUDED")
            @RequestParam(required = false) String gradeStatus,
            @Parameter(description = "플래그: DELINQUENCY / TAX_ARREARS / CLOSED / BANKRUPTCY")
            @RequestParam(required = false) String flag
    ) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                creditInfoService.getCreditInfos(companyName, gradeStatus, flag));
    }
}
