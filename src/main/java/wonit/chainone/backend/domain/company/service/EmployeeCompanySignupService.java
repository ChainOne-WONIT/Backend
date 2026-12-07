package wonit.chainone.backend.domain.company.service;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.dto.response.SignupApplicationDetailResponse;
import wonit.chainone.backend.domain.company.dto.response.SignupApplicationDetailResponse.SignupCheck;
import wonit.chainone.backend.domain.company.dto.response.SignupApplicationSummaryResponse;
import wonit.chainone.backend.domain.company.dto.response.SignupApprovalResponse;
import wonit.chainone.backend.domain.company.dto.response.SignupRejectionResponse;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.exception.CompanySignupErrorCode;
import wonit.chainone.backend.domain.company.repository.EmployeeCompanyOperationsRepository;
import wonit.chainone.backend.domain.employee.service.EmployeeOperationsAccess;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmployeeCompanySignupService {
    private static final Set<String> VIEW_REASONS = Set.of("가입 심사", "고객 문의 대응", "사후 점검");

    private final EmployeeCompanyOperationsRepository companyRepository;
    private final EmployeeOperationsAccess operationsAccess;

    public List<SignupApplicationSummaryResponse> findSignups(Jwt jwt, String status, String companyName) {
        operationsAccess.requireAdmin(jwt);
        List<CompanyStatus> statuses = parseStatuses(status);
        return companyRepository.findSignupApplications(statuses, companyName == null ? "" : companyName.strip());
    }

    public SignupApplicationDetailResponse findSignup(Jwt jwt, Long companyId, String reason) {
        operationsAccess.requireAdmin(jwt);
        validateCompanyId(companyId);
        if (reason == null || !VIEW_REASONS.contains(reason.strip())) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER);
        }
        var company = companyRepository.findSignupCompany(companyId)
                .orElseThrow(() -> new GeneralException(GeneralErrorCode.USER_NOT_FOUND));
        String businessNo = company.businessNo();
        boolean validNumber = businessNo != null && businessNo.matches("\\d{10}|\\d{3}-\\d{2}-\\d{5}");
        List<SignupCheck> checks = List.of(
                new SignupCheck("사업자등록번호 형식", validNumber ? "정상" : "형식 오류", validNumber),
                new SignupCheck("같은 사업자등록번호로 가입한 기업", company.duplicateNumber() ? "있음" : "없음", !company.duplicateNumber()),
                new SignupCheck("필수 약관 동의", null, null),
                new SignupCheck("아이디 중복", company.duplicateLogin() ? "있음" : "없음", !company.duplicateLogin()));
        return new SignupApplicationDetailResponse(
                companyId, company.createdAt(), company.status(), company.companyName(), businessNo, company.ceoName(),
                company.industry(), null, company.address(), null, null, null, null, null, company.loginId(),
                companyRepository.findSignupTerms(companyId), null, checks);
    }

    @Transactional
    public SignupApprovalResponse approveSignup(Jwt jwt, Long companyId) {
        long employeeId = operationsAccess.requireAdmin(jwt);
        changePendingStatus(companyId, CompanyStatus.APPROVED);
        LocalDateTime now = LocalDateTime.now();
        companyRepository.insertSignupDecisionLog(companyId, employeeId, LogActionType.SIGNUP_APPROVE, null, now);
        return new SignupApprovalResponse(companyId, CompanyStatus.APPROVED, now,
                companyRepository.findEmployeeName(employeeId).orElse(null));
    }

    @Transactional
    public SignupRejectionResponse rejectSignup(Jwt jwt, Long companyId, String reason) {
        long employeeId = operationsAccess.requireAdmin(jwt);
        if (reason == null || reason.isBlank() || reason.length() > 255) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER);
        }
        String trimmed = reason.strip();
        changePendingStatus(companyId, CompanyStatus.REJECTED);
        LocalDateTime now = LocalDateTime.now();
        companyRepository.insertSignupDecisionLog(companyId, employeeId, LogActionType.SIGNUP_REJECT, trimmed, now);
        return new SignupRejectionResponse(companyId, CompanyStatus.REJECTED, now,
                companyRepository.findEmployeeName(employeeId).orElse(null), trimmed);
    }

    private void changePendingStatus(Long companyId, CompanyStatus status) {
        validateCompanyId(companyId);
        if (companyRepository.updatePendingStatus(companyId, status) == 0) {
            if (!companyRepository.exists(companyId)) {
                throw new GeneralException(GeneralErrorCode.USER_NOT_FOUND);
            }
            throw new GeneralException(CompanySignupErrorCode.SIGNUP_STATUS_CONFLICT);
        }
    }

    private void validateCompanyId(Long companyId) {
        if (companyId == null || companyId <= 0) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER);
        }
    }

    private List<CompanyStatus> parseStatuses(String raw) {
        if (raw == null) {
            return List.copyOf(EnumSet.allOf(CompanyStatus.class));
        }
        EnumSet<CompanyStatus> statuses = EnumSet.noneOf(CompanyStatus.class);
        try {
            for (String value : raw.split(",", -1)) {
                statuses.add(CompanyStatus.valueOf(value.strip()));
            }
        } catch (IllegalArgumentException exception) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER);
        }
        return List.copyOf(statuses);
    }
}
