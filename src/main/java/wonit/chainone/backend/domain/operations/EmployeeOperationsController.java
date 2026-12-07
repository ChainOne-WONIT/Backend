package wonit.chainone.backend.domain.operations;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.code.GeneralSuccessCode;

@RestController
@RequestMapping("/api/v1/employees")
@RequiredArgsConstructor
@Tag(name = "은행 운영 - 처리·조회 기록")
public class EmployeeOperationsController {
    private final EmployeeOperationsService service;

    @GetMapping("/logs/me")
    @Operation(summary = "내 처리·조회 기록",
            description = "운영의 처리·조회 기록과 같은 기록을 로그인한 직원 본인 것만 돌려줍니다 (심사·여신·운영 모두). since 이후, 최근 순.")
    public ApiResponse<List<EmployeeLogResponse>> findMyLogs(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime since,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(), service.findMyLogs(jwt, since, size));
    }

    @GetMapping("/logs")
    @Operation(summary = "처리·조회 기록 열람")
    public ApiResponse<List<EmployeeLogResponse>> findLogs(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "") String employeeName,
            @RequestParam(required = false) EmployeeOperationsLogAction actionType,
            @RequestParam(defaultValue = "") String target, @RequestParam(required = false) Integer size) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                service.findLogs(jwt, from, to, employeeName, actionType, target, size));
    }
}
