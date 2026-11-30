package wonit.chainone.backend.domain.auth.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.auth.dto.request.LoginRequest;
import wonit.chainone.backend.domain.auth.dto.response.LoginResponse;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.JwtTokenProvider;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final CompanyRepository companyRepository;
    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;


    //기업 로그인
    @Transactional(readOnly = true)
    public LoginResponse loginCompany(LoginRequest request) {
        Company company = companyRepository.findByLoginId(request.loginId())
                .orElseThrow(() -> new GeneralException(AuthErrorCode.LOGIN_FAILED));
        if (!passwordEncoder.matches(request.password(), company.getPassword())) {
            throw new GeneralException(AuthErrorCode.LOGIN_FAILED);
        }
        if (Boolean.TRUE.equals(company.getLocked()) || company.getStatus() != CompanyStatus.APPROVED) {
            throw new GeneralException(AuthErrorCode.ACCOUNT_UNAVAILABLE);
        }
        return new LoginResponse(jwtTokenProvider.createAccessToken("COMPANY", company.getId(), "COMPANY"));
    }


    //행원 로그인
    @Transactional(readOnly = true)
    public LoginResponse loginEmployee(LoginRequest request) {
        Employee employee = employeeRepository.findByEmployeeNumber(request.loginId())
                .orElseThrow(() -> new GeneralException(AuthErrorCode.LOGIN_FAILED));
        if (!passwordEncoder.matches(request.password(), employee.getPassword())) {
            throw new GeneralException(AuthErrorCode.LOGIN_FAILED);
        }
        return new LoginResponse(jwtTokenProvider.createAccessToken("EMPLOYEE", employee.getId(), employee.getRole().name()));
    }
}
