package wonit.chainone.backend.domain.operations;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.code.GeneralSuccessCode;

@RestController
@RequestMapping("/api/v1/employees")
@RequiredArgsConstructor
@Tag(name = "은행 운영 - 기록 및 설정")
public class EmployeeOperationsController {
    private final EmployeeOperationsService service;

    @GetMapping("/logs")
    @Operation(summary = "처리·조회 기록 열람")
    public ApiResponse<List<EmployeeLogResponse>> findLogs(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "") String employeeName, @RequestParam(required = false) LogActionType actionType,
            @RequestParam(defaultValue = "") String target, @RequestParam(required = false) Integer size) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(),
                service.findLogs(jwt, from, to, employeeName, actionType, target, size));
    }

    @PutMapping("/settings")
    @Operation(summary = "운영 설정값 저장")
    public ApiResponse<OperationsSettings> saveSettings(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody OperationsSettings settings) {
        return ApiResponse.onSuccess(GeneralSuccessCode.OK.getMessage(), service.saveSettings(jwt, settings));
    }
}
