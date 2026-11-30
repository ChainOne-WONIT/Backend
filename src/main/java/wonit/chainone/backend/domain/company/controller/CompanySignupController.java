package wonit.chainone.backend.domain.company.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.company.dto.request.CompanySignupRequest;
import wonit.chainone.backend.domain.company.dto.response.CompanySignupResponse;
import wonit.chainone.backend.domain.company.service.CompanySignupService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;

@RestController
@RequestMapping("/api/v1/companies")
@RequiredArgsConstructor
@Tag(name = "기업 가입 API")
public class CompanySignupController {
    private final CompanySignupService companySignupService;

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "기업 회원가입 신청", description = "기업 정보를 PENDING 상태로 저장하고 약관 동의를 기록합니다.")
    public ApiResponse<CompanySignupResponse> signup(@Valid @RequestBody CompanySignupRequest request) {
        return ApiResponse.onSuccess("기업 가입 신청이 접수되었습니다.", companySignupService.signup(request));
    }
}
