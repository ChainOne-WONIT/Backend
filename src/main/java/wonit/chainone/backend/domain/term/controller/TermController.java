package wonit.chainone.backend.domain.term.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.term.dto.response.TermListResponse;
import wonit.chainone.backend.domain.term.service.TermService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;

@RestController
@RequestMapping("/api/v1/terms")
@RequiredArgsConstructor
@Tag(name = "약관 API")
public class TermController {
    private final TermService termService;

    @GetMapping
    @Operation(summary = "약관 목록 조회",
            description = "지금 쓰는(active) 약관 목록을 조회합니다. 로그인 전에도 호출할 수 있습니다.")
    public ApiResponse<TermListResponse> getTerms(@RequestParam(required = false) String termType) {
        return ApiResponse.onSuccess("약관 목록 조회에 성공했습니다.", termService.getTerms(termType));
    }
}
