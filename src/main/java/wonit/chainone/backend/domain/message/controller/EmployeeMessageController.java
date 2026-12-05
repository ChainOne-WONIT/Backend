package wonit.chainone.backend.domain.message.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.message.dto.response.EmployeeMessageResponse;
import wonit.chainone.backend.domain.message.service.EmployeeMessageService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;

@RestController
@RequestMapping("/api/v1/employees/messages")
@RequiredArgsConstructor
@Tag(name = "은행 공통 알림 API")
public class EmployeeMessageController {
    private final EmployeeMessageService employeeMessageService;

    @GetMapping
    @Operation(summary = "알림 목록 조회")
    public ApiResponse<List<EmployeeMessageResponse>> messages(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("알림 목록을 조회했습니다.", employeeMessageService.messages(jwt));
    }

    @PostMapping("/{id}/read")
    @Operation(summary = "알림 읽음 처리")
    public ApiResponse<Void> read(@PathVariable String id, @AuthenticationPrincipal Jwt jwt) {
        employeeMessageService.read(id, jwt);
        return ApiResponse.onSuccess("알림을 읽음 처리했습니다.");
    }
}
