package wonit.chainone.backend.domain.company.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.company.dto.response.CompanyAccountResponse;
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
}
