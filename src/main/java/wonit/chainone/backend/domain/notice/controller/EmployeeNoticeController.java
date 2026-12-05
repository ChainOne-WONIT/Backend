package wonit.chainone.backend.domain.notice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.notice.dto.response.NoticeListResponse;
import wonit.chainone.backend.domain.notice.service.EmployeeNoticeService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;

@RestController
@RequestMapping("/api/v1/employees/notices")
@RequiredArgsConstructor
@Tag(name = "은행 공통 공지 API")
public class EmployeeNoticeController {
    private final EmployeeNoticeService employeeNoticeService;

    @GetMapping
    @Operation(summary = "공지·업무 규정 목록 조회")
    public ApiResponse<NoticeListResponse> notices(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess("공지 목록을 조회했습니다.", employeeNoticeService.notices(jwt));
    }
}
