package wonit.chainone.backend.domain.log.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.log.dto.response.EmployeeLogResponse;
import wonit.chainone.backend.domain.log.service.EmployeeLogService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;

@RestController
@RequestMapping("/api/v1/employees/me")
@RequiredArgsConstructor
@Validated
@Tag(name = "직원 처리 기록 API")
public class EmployeeLogController {
    private final EmployeeLogService employeeLogService;

    @GetMapping("/logs")
    @Operation(summary = "내 처리·조회 기록 조회")
    public ApiResponse<List<EmployeeLogResponse>> myLogs(
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime since,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.onSuccess("내 처리 기록을 조회했습니다.",
                employeeLogService.myLogs(size, since, jwt));
    }
}
