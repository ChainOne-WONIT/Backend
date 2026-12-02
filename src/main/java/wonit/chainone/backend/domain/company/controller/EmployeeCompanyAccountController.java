package wonit.chainone.backend.domain.company.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.company.dto.request.CompanyAccountUnlockRequest;
import wonit.chainone.backend.domain.company.dto.response.CompanyAccountResponse;
import wonit.chainone.backend.domain.company.dto.response.CompanyAccountUnlockResponse;
import wonit.chainone.backend.domain.company.service.EmployeeCompanyAccountService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.code.GeneralSuccessCode;

@RestController
@RequestMapping("/api/v1/employees/companies")
@RequiredArgsConstructor
@Tag(name = "은행 운영 - 기업 계정 관리")
public class EmployeeCompanyAccountController {
    private final EmployeeCompanyAccountService accountService;

    @GetMapping("/locks")
    @Operation(summary = "기업 계정 목록 조회", description = "ADMIN 전용. locked=true이면 잠긴 계정만 조회합니다.")
    public ApiResponse<List<CompanyAccountResponse>> findAccounts(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "query", defaultValue = "") String query,
            @RequestParam(name = "locked", defaultValue = "false") boolean locked) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(), accountService.findAccounts(jwt, query, locked));
    }

    @PostMapping("/{companyId}/unlock")
    @Operation(summary = "기업 계정 잠금 해제", description = "ADMIN이 본인 확인 후 승인된 기업의 잠금을 해제하고 임시 비밀번호를 발급합니다.")
    public ResponseEntity<ApiResponse<CompanyAccountUnlockResponse>> unlockAccount(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("companyId") Long companyId,
            @Valid @RequestBody CompanyAccountUnlockRequest request) {
        var result = accountService.unlockAccount(jwt, companyId, request.reason());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(), result));
    }
}
