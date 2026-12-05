package wonit.chainone.backend.domain.auth.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import wonit.chainone.backend.domain.auth.dto.request.LoginRequest;
import wonit.chainone.backend.domain.auth.dto.response.LoginResponse;
import wonit.chainone.backend.domain.auth.dto.response.EmployeeNetworkResponse;
import wonit.chainone.backend.domain.auth.service.AuthService;
import wonit.chainone.backend.domain.auth.service.EmployeeNetworkService;
import wonit.chainone.backend.global.apiPayload.ApiResponse;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "인증 API")
public class AuthController {
    private final AuthService authService;
    private final EmployeeNetworkService employeeNetworkService;

    @Operation(summary = "행원 내부망 확인", description = "접속 IP가 설정된 은행 내부망 대역에 속하는지 확인합니다.")
    @GetMapping("/employees/network")
    public ApiResponse<EmployeeNetworkResponse> employeeNetwork(HttpServletRequest request) {
        return ApiResponse.onSuccess("성공적으로 처리되었습니다.", employeeNetworkService.check(request));
    }

    @Operation(summary = "로그인 API", description = "기업 회원의 아이디와 비밀번호를 검증하고 Access Token을 발급합니다..")
    @PostMapping("/companies/login")
    public ApiResponse<LoginResponse> loginCompany(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.onSuccess("로그인에 성공했습니다.", authService.loginCompany(request));
    }

    @Operation(summary = "로그인 API", description = "행원의 아이디와 비밀번호를 검증하고 Access Token을 발급합니다.")
    @PostMapping("/employees/login")
    public ApiResponse<LoginResponse> loginEmployee(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.onSuccess("로그인에 성공했습니다.", authService.loginEmployee(request));
    }
}
