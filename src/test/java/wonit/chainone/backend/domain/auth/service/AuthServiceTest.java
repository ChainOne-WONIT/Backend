package wonit.chainone.backend.domain.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.auth.dto.request.LoginRequest;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.JwtTokenProvider;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    @Mock CompanyRepository companyRepository;
    @Mock EmployeeRepository employeeRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtTokenProvider jwtTokenProvider;
    @InjectMocks AuthService authService;

    private final LoginRequest request = new LoginRequest("login", "password");

    @Test
    void companyLoginIssuesCompanyToken() {
        Company company = Company.builder().loginId("login").password("hash")
                .status(CompanyStatus.APPROVED).locked(false).build();
        ReflectionTestUtils.setField(company, "id", 42L);
        when(companyRepository.findByLoginId("login")).thenReturn(Optional.of(company));
        when(passwordEncoder.matches("password", "hash")).thenReturn(true);
        when(jwtTokenProvider.createAccessToken("COMPANY", 42L, "COMPANY")).thenReturn("token");

        assertEquals("token", authService.loginCompany(request).accessToken());
        verify(jwtTokenProvider).createAccessToken("COMPANY", 42L, "COMPANY");
    }

    @Test
    void wrongPasswordDoesNotIssueToken() {
        Company company = Company.builder().loginId("login").password("hash")
                .status(CompanyStatus.APPROVED).build();
        when(companyRepository.findByLoginId("login")).thenReturn(Optional.of(company));

        GeneralException error = assertThrows(GeneralException.class, () -> authService.loginCompany(request));

        assertEquals(AuthErrorCode.LOGIN_FAILED, error.getErrorCode());
        verify(jwtTokenProvider, never()).createAccessToken(anyString(), org.mockito.ArgumentMatchers.any(), anyString());
    }

    @Test
    void lockedCompanyDoesNotIssueToken() {
        Company company = Company.builder().loginId("login").password("hash")
                .status(CompanyStatus.APPROVED).locked(true).build();
        when(companyRepository.findByLoginId("login")).thenReturn(Optional.of(company));
        when(passwordEncoder.matches("password", "hash")).thenReturn(true);

        GeneralException error = assertThrows(GeneralException.class, () -> authService.loginCompany(request));

        assertEquals(AuthErrorCode.ACCOUNT_UNAVAILABLE, error.getErrorCode());
    }

    @Test
    void employeeLoginUsesEmployeeNumberAndRole() {
        Employee employee = Employee.builder().employeeNumber("login").password("hash")
                .role(EmployeeRole.REVIEWER).build();
        ReflectionTestUtils.setField(employee, "id", 7L);
        when(employeeRepository.findByEmployeeNumber("login")).thenReturn(Optional.of(employee));
        when(passwordEncoder.matches("password", "hash")).thenReturn(true);
        when(jwtTokenProvider.createAccessToken("EMPLOYEE", 7L, "REVIEWER")).thenReturn("token");

        assertEquals("token", authService.loginEmployee(request).accessToken());
        verify(jwtTokenProvider).createAccessToken("EMPLOYEE", 7L, "REVIEWER");
    }
}
