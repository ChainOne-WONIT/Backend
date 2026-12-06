package wonit.chainone.backend.domain.company.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.company.dto.request.CreditInfoUpdateRequest;
import wonit.chainone.backend.domain.company.dto.response.CreditInfoLogResponse;
import wonit.chainone.backend.domain.company.dto.response.CreditInfoResponse;
import wonit.chainone.backend.domain.company.service.CreditInfoService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.code.GeneralSuccessCode;

@RestController
@RequiredArgsConstructor
@Tag(name = "기업 심사 정보 API")
public class CreditInfoController {
    private final CreditInfoService creditInfoService;

    @GetMapping("/api/v1/credit-infos")
    @Operation(summary = "[R0310] 기업 심사 정보 목록",
            description = "기업마다 가장 최근의 심사 정보와 최신 등급을 조회합니다. 심사 역할(REVIEWER)만 호출할 수 있습니다.")
    public ApiResponse<List<CreditInfoResponse>> getCreditInfos(
            @Parameter(description = "기업 이름에 포함된 글자")
            @RequestParam(required = false) String companyName,
            @Parameter(description = "등급: STABLE / WATCH / EXCLUDED")
            @RequestParam(required = false) String gradeStatus,
            @Parameter(description = "플래그: DELINQUENCY / TAX_ARREARS / BANKRUPTCY")
            @RequestParam(required = false) String flag
    ) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                creditInfoService.getCreditInfos(companyName, gradeStatus, flag));
    }

    @GetMapping("/api/v1/credit-infos/logs")
    @Operation(summary = "[R0320] 기업 심사 정보 수정 이력",
            description = "기업 심사 정보 수정 기록을 최근 순으로 조회합니다. 수정 내용은 수정 전후 심사 정보를 비교해 만듭니다. "
                    + "심사 역할(REVIEWER)만 호출할 수 있습니다.")
    public ApiResponse<List<CreditInfoLogResponse>> getCreditInfoLogs(
            @Parameter(description = "기업 이름에 포함된 글자")
            @RequestParam(required = false) String companyName,
            @Parameter(description = "수정한 직원 이름")
            @RequestParam(required = false) String employeeName,
            @Parameter(description = "수정일 시작 (yyyy-MM-dd, 포함)")
            @RequestParam(required = false) String from,
            @Parameter(description = "수정일 끝 (yyyy-MM-dd, 포함)")
            @RequestParam(required = false) String to
    ) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                creditInfoService.getCreditInfoLogs(companyName, employeeName, from, to));
    }

    @PostMapping("/api/v1/companies/{companyId}/credit-infos")
    @Operation(summary = "[R0311] 기업 심사 정보 수정",
            description = "기존 줄을 고치지 않고 심사 정보 새 줄을 추가합니다. 보내지 않은 값은 직전 값을 씁니다. "
                    + "수정 사유는 처리 기록(log)에 남습니다. 심사 역할(REVIEWER)만 호출할 수 있습니다.")
    public ApiResponse<CreditInfoResponse> updateCreditInfo(
            @Parameter(description = "기업 ID") @PathVariable Long companyId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreditInfoUpdateRequest request
    ) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                creditInfoService.updateCreditInfo(companyId, employeeId(jwt), request));
    }

    /** 토큰 subject는 "EMPLOYEE:{직원 id}" 형식입니다. */
    private Long employeeId(Jwt jwt) {
        String subject = jwt.getSubject();
        return Long.valueOf(subject.substring(subject.indexOf(':') + 1));
    }
}
