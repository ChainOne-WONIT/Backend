package wonit.chainone.backend.domain.company.service;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.dto.response.SignupApplicationDetailResponse;
import wonit.chainone.backend.domain.company.dto.response.SignupApplicationDetailResponse.SignupCheck;
import wonit.chainone.backend.domain.company.dto.response.SignupApplicationDetailResponse.TermConsent;
import wonit.chainone.backend.domain.company.dto.response.SignupApplicationSummaryResponse;
import wonit.chainone.backend.domain.company.dto.response.SignupApplicationSummaryResponse.OptionalConsents;
import wonit.chainone.backend.domain.company.dto.response.SignupApprovalResponse;
import wonit.chainone.backend.domain.company.dto.response.SignupRejectionResponse;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.enums.LogTargetType;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.repository.CompanyTermRepository;
import wonit.chainone.backend.domain.term.repository.TermRepository;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmployeeCompanySignupService {
    private static final Set<String> VIEW_REASONS = Set.of("가입 심사", "고객 문의 대응", "사후 점검");
    private final CompanyRepository companyRepository;
    private final CompanyTermRepository companyTermRepository;
    private final TermRepository termRepository;
    private final EmployeeRepository employeeRepository;
    private final LogRepository logRepository;

    public List<SignupApplicationSummaryResponse> findSignups(Jwt jwt, String status, String companyName) {
        requireAdmin(jwt);
        List<CompanyStatus> statuses = parseStatuses(status);
        List<Company> companies = companyRepository.findSignupApplications(statuses,
                companyName == null ? "" : companyName.strip());
        if (companies.isEmpty()) {
            return List.of();
        }
        List<Long> ids = companies.stream().map(Company::getId).toList();
        Map<Long, List<CompanyTerm>> consents = companyTermRepository.findSignupConsents(ids).stream()
                .collect(Collectors.groupingBy(consent -> consent.getCompany().getId()));
        Map<Long, Log> decisions = logRepository.findLatestSignupDecisions(ids, LogTargetType.COMPANY_SIGNUP)
                .stream().collect(Collectors.toMap(log -> log.getCompany().getId(), log -> log));
        return companies.stream().map(company -> summary(company,
                consents.getOrDefault(company.getId(), List.of()), decisions.get(company.getId()))).toList();
    }

    @Transactional
    public SignupApplicationDetailResponse findSignup(Jwt jwt, Long companyId, String reason) {
        Employee employee = requireAdmin(jwt);
        if (companyId == null || companyId <= 0 || reason == null || !VIEW_REASONS.contains(reason.strip())) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER);
        }
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new GeneralException(GeneralErrorCode.USER_NOT_FOUND));
        List<CompanyTerm> consents = companyTermRepository.findSignupConsents(List.of(companyId));
        List<Term> activeTerms = termRepository.findAllByActiveTrue();
        List<TermConsent> terms = termResponses(consents, activeTerms);
        List<SignupCheck> checks = signupChecks(company, consents, activeTerms);
        logRepository.saveAndFlush(Log.builder().employee(employee).company(company)
                .targetId(companyId).targetType(LogTargetType.COMPANY_SIGNUP)
                .actionType(LogActionType.VIEW_EVALUATION).outcome(LogOutcome.SUCCESS)
                .reason(reason.strip()).build());
        return new SignupApplicationDetailResponse(company.getId(), company.getCreatedAt(), company.getStatus(),
                company.getCompanyName(), company.getBusinessNumber(), company.getCeoName(), company.getIndustry(),
                company.getPostalCode(), company.getAddress(), company.getAddressDetail(), company.getContactName(),
                company.getContactDepartmentPosition(), company.getContactPhone(), company.getContactEmail(),
                company.getLoginId(), terms, null, checks);
    }

    @Transactional
    public SignupApprovalResponse approveSignup(Jwt jwt, Long companyId) {
        Employee employee = requireAdmin(jwt);
        Company company = findSignupForUpdate(companyId);
        company.approveSignup();
        Log decision = recordSignupDecision(company, employee, LogActionType.APPROVE, null);
        return new SignupApprovalResponse(company.getId(), company.getStatus(), decision.getCreatedAt(), employee.getName());
    }

    @Transactional
    public SignupRejectionResponse rejectSignup(Jwt jwt, Long companyId, String reason) {
        Employee employee = requireAdmin(jwt);
        if (reason == null || reason.isBlank() || reason.length() > 255) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER);
        }
        Company company = findSignupForUpdate(companyId);
        company.rejectSignup();
        Log decision = recordSignupDecision(company, employee, LogActionType.REJECT, reason.strip());
        return new SignupRejectionResponse(company.getId(), company.getStatus(), decision.getCreatedAt(),
                employee.getName(), decision.getReason());
    }

    private Company findSignupForUpdate(Long companyId) {
        if (companyId == null || companyId <= 0) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER);
        }
        return companyRepository.findSignupForUpdate(companyId)
                .orElseThrow(() -> new GeneralException(GeneralErrorCode.USER_NOT_FOUND));
    }

    private Log recordSignupDecision(Company company, Employee employee, LogActionType action, String reason) {
        return logRepository.saveAndFlush(Log.builder()
                .company(company).employee(employee).targetId(company.getId()).targetType(LogTargetType.COMPANY_SIGNUP)
                .outcome(LogOutcome.SUCCESS).actionType(action).reason(reason).build());
    }

    private Employee requireAdmin(Jwt jwt) {
        if (jwt == null || !"EMPLOYEE".equals(jwt.getClaimAsString("accountType"))
                || !"ADMIN".equals(jwt.getClaimAsString("role"))) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
        String subject = jwt.getSubject();
        if (subject == null || !subject.matches("EMPLOYEE:[1-9][0-9]*")) {
            throw new GeneralException(AuthErrorCode.TOKEN_INVALID);
        }
        long employeeId;
        try {
            employeeId = Long.parseLong(subject.substring("EMPLOYEE:".length()));
        } catch (NumberFormatException exception) {
            throw new GeneralException(AuthErrorCode.TOKEN_INVALID);
        }
        return employeeRepository.findById(employeeId)
                .filter(employee -> employee.getRole() == EmployeeRole.ADMIN)
                .orElseThrow(() -> new GeneralException(AuthErrorCode.ACCESS_DENIED));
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

    private SignupApplicationSummaryResponse summary(Company company, List<CompanyTerm> consents, Log decision) {
        boolean matchesStatus = decision != null
                && ((company.getStatus() == CompanyStatus.APPROVED && decision.getActionType() == LogActionType.APPROVE)
                    || (company.getStatus() == CompanyStatus.REJECTED && decision.getActionType() == LogActionType.REJECT));
        Log currentDecision = matchesStatus ? decision : null;
        return new SignupApplicationSummaryResponse(company.getId(), company.getCompanyName(), company.getLoginId(),
                company.getBusinessNumber(), company.getCeoName(), company.getIndustry(), company.getCreatedAt(),
                optionalConsents(consents), company.getStatus(),
                currentDecision == null ? null : currentDecision.getCreatedAt(),
                currentDecision == null || currentDecision.getEmployee() == null ? null : currentDecision.getEmployee().getName(),
                currentDecision != null && currentDecision.getActionType() == LogActionType.REJECT ? currentDecision.getReason() : null);
    }

    private OptionalConsents optionalConsents(List<CompanyTerm> consents) {
        return new OptionalConsents(hasOptionalConsent(consents, "FINANCIAL_INFO", "금융거래정보 제공 동의"),
                hasOptionalConsent(consents, "CREDIT_INFO", "신용정보 제공 동의"));
    }

    private boolean hasOptionalConsent(List<CompanyTerm> consents, String type, String titlePrefix) {
        return consents.stream().anyMatch(consent -> {
            Term term = consent.getTerm();
            if (!Boolean.TRUE.equals(term.getActive()) || term.isRequiredForSignup()
                    || !Boolean.TRUE.equals(consent.getAgreed())) {
                return false;
            }
            // Canonical codes take precedence; titles support existing data without agreed type codes.
            if ("FINANCIAL_INFO".equals(term.getTermType()) || "CREDIT_INFO".equals(term.getTermType())) {
                return type.equals(term.getTermType());
            }
            return term.getTermTitle() != null && term.getTermTitle().startsWith(titlePrefix);
        });
    }

    private List<TermConsent> termResponses(List<CompanyTerm> consents, List<Term> activeTerms) {
        Map<Long, Term> terms = new LinkedHashMap<>();
        activeTerms.forEach(term -> terms.put(term.getId(), term));
        Map<Long, Boolean> agreements = new HashMap<>();
        consents.forEach(consent -> {
            terms.put(consent.getTerm().getId(), consent.getTerm());
            agreements.put(consent.getTerm().getId(), Boolean.TRUE.equals(consent.getAgreed()));
        });
        return terms.values().stream().sorted(Comparator.comparing(Term::getId))
                .map(term -> new TermConsent(term.getId(), term.getTermTitle(), term.isRequiredForSignup(),
                        agreements.getOrDefault(term.getId(), false))).toList();
    }

    private List<SignupCheck> signupChecks(Company company, List<CompanyTerm> consents, List<Term> activeTerms) {
        String number = company.getBusinessNumber();
        boolean formatValid = number != null && number.matches("\\d{10}|\\d{3}-\\d{2}-\\d{5}");
        boolean duplicateNumber = companyRepository.existsOtherBusinessNumber(company.getId(),
                number == null ? "" : number.replace("-", ""));
        boolean duplicateLogin = companyRepository.existsByLoginIdAndIdNot(company.getLoginId(), company.getId());
        Set<Long> agreedIds = consents.stream().filter(consent -> Boolean.TRUE.equals(consent.getAgreed()))
                .map(consent -> consent.getTerm().getId()).collect(Collectors.toSet());
        List<Term> required = activeTerms.stream().filter(Term::isRequiredForSignup).toList();
        long agreedCount = required.stream().filter(term -> agreedIds.contains(term.getId())).count();
        boolean allRequiredAgreed = !required.isEmpty() && agreedCount == required.size();
        String requiredResult = required.isEmpty() ? "필수 약관 없음"
                : allRequiredAgreed ? required.size() + "개 모두 동의" : required.size() + "개 중 " + agreedCount + "개 동의";
        return List.of(new SignupCheck("사업자등록번호 형식", formatValid ? "정상" : "형식 오류", formatValid),
                new SignupCheck("같은 사업자등록번호로 가입한 기업", duplicateNumber ? "있음" : "없음", !duplicateNumber),
                new SignupCheck("필수 약관 동의", requiredResult, allRequiredAgreed),
                new SignupCheck("아이디 중복", duplicateLogin ? "있음" : "없음", !duplicateLogin));
    }
}
