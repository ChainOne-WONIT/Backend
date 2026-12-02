package wonit.chainone.backend.domain.company.service;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.dto.response.CompanyAccountResponse;
import wonit.chainone.backend.domain.company.dto.response.CompanyAccountUnlockResponse;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.exception.CompanyAccountErrorCode;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.service.EmployeeOperationsAccess;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.enums.LogTargetType;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmployeeCompanyAccountService {
    private static final SecureRandom PASSWORD_RANDOM = new SecureRandom();

    private final CompanyRepository companyRepository;
    private final LogRepository logRepository;
    private final EmployeeOperationsAccess operationsAccess;
    private final PasswordEncoder passwordEncoder;

    public List<CompanyAccountResponse> findAccounts(Jwt jwt, String query, boolean lockedOnly) {
        operationsAccess.requireAdmin(jwt);
        String search = query.strip();
        String numberQuery = search.matches("[0-9-]+") ? search.replace("-", "") : "";
        return companyRepository.findCompanyAccounts(search, numberQuery, lockedOnly).stream()
                .map(this::accountResponse)
                .toList();
    }

    @Transactional
    public CompanyAccountUnlockResponse unlockAccount(Jwt jwt, Long companyId, String reason) {
        Employee employee = operationsAccess.requireAdmin(jwt);
        if (companyId == null || companyId <= 0 || reason == null || reason.isBlank() || reason.length() > 255) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER);
        }
        Company company = companyRepository.findCompanyForUpdate(companyId)
                .orElseThrow(() -> new GeneralException(GeneralErrorCode.USER_NOT_FOUND));
        if (company.getStatus() != CompanyStatus.APPROVED) {
            throw new GeneralException(CompanyAccountErrorCode.COMPANY_NOT_APPROVED);
        }

        String temporaryPassword = issueTemporaryPassword();
        company.unlockAccount(passwordEncoder.encode(temporaryPassword));
        logRepository.saveAndFlush(Log.builder()
                .actionType(LogActionType.UNLOCK)
                .outcome(LogOutcome.SUCCESS)
                .targetType(LogTargetType.COMPANY_ACCOUNT)
                .targetId(company.getId())
                .company(company)
                .employee(employee)
                .reason(reason.strip())
                .build());
        return new CompanyAccountUnlockResponse(
                company.getId(), company.getLocked(), company.getLoginFailCount(), temporaryPassword);
    }

    private CompanyAccountResponse accountResponse(Company company) {
        Integer failureCount = company.getLoginFailCount();
        return new CompanyAccountResponse(
                company.getId(), company.getLoginId(), company.getBusinessNumber(), company.getCompanyName(),
                company.getStatus(), failureCount == null ? 0 : failureCount, Boolean.TRUE.equals(company.getLocked()));
    }

    private String issueTemporaryPassword() {
        byte[] bytes = new byte[18];
        PASSWORD_RANDOM.nextBytes(bytes);
        return "Tmp-" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
