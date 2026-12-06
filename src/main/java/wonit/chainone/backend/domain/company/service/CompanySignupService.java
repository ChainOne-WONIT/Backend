package wonit.chainone.backend.domain.company.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.dto.request.CompanySignupRequest;
import wonit.chainone.backend.domain.company.dto.request.TermConsentRequest;
import wonit.chainone.backend.domain.company.dto.response.CompanySignupResponse;
import wonit.chainone.backend.domain.company.dto.response.SignupAvailabilityResponse;
import wonit.chainone.backend.domain.company.dto.response.SignupTermResponse;
import wonit.chainone.backend.domain.company.dto.response.IndustryOptionResponse;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.enums.Industry;
import java.util.Arrays;
import wonit.chainone.backend.domain.company.exception.CompanySignupErrorCode;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.account.repository.AccountRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.repository.CompanyTermRepository;
import wonit.chainone.backend.domain.term.repository.TermRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@RequiredArgsConstructor
public class CompanySignupService {
    private final CompanyRepository companyRepository;
    private final TermRepository termRepository;
    private final CompanyTermRepository companyTermRepository;
    private final AccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public SignupAvailabilityResponse loginIdAvailability(String loginId) {
        return new SignupAvailabilityResponse(!companyRepository.existsByLoginId(loginId));
    }

    @Transactional(readOnly = true)
    public SignupAvailabilityResponse businessNumberAvailability(String businessNumber) {
        return new SignupAvailabilityResponse(
                !companyRepository.existsByBusinessNumber(businessNumber.replace("-", "")));
    }

    @Transactional(readOnly = true)
    public List<SignupTermResponse> activeTerms() {
        return termRepository.findAllByActiveTrue().stream()
                .map(term -> new SignupTermResponse(term.getId(), term.getTermType(),
                        term.getTermTitle(), term.getVersion(), term.getTermUrl(),
                        term.isRequiredForSignup()))
                .toList();
    }

    public List<IndustryOptionResponse> industries() {
        return Arrays.stream(Industry.values())
                .map(industry -> new IndustryOptionResponse(industry.name(), industry.getLabel()))
                .toList();
    }

    @Transactional
    public CompanySignupResponse signup(CompanySignupRequest request) {
        if (!request.password().equals(request.passwordConfirm())) {
            throw new GeneralException(CompanySignupErrorCode.PASSWORD_MISMATCH);
        }
        String businessNumber = request.businessNumber().replace("-", "");
        if (companyRepository.existsByLoginId(request.loginId())) {
            throw new GeneralException(CompanySignupErrorCode.LOGIN_ID_ALREADY_USED);
        }
        if (companyRepository.existsByBusinessNumber(businessNumber)) {
            throw new GeneralException(CompanySignupErrorCode.BUSINESS_NUMBER_ALREADY_USED);
        }

        String bankCode = request.payoutAccount().bankCode();
        String accountCode = request.payoutAccount().accountCode().trim();
        if (accountRepository.existsByBankCodeAndAccountCode(bankCode, accountCode)) {
            throw new GeneralException(CompanySignupErrorCode.PAYOUT_ACCOUNT_ALREADY_USED);
        }

        List<Term> activeTerms = termRepository.findAllByActiveTrue();
        if (activeTerms.isEmpty()) {
            throw new GeneralException(CompanySignupErrorCode.TERMS_UNAVAILABLE);
        }
        Map<Long, Term> activeTermsById = new HashMap<>();
        activeTerms.forEach(term -> activeTermsById.put(term.getId(), term));
        Map<Long, Boolean> submittedConsents = new HashMap<>();
        for (TermConsentRequest consent : request.consents()) {
            if (submittedConsents.putIfAbsent(consent.termId(), consent.agreed()) != null) {
                throw new GeneralException(CompanySignupErrorCode.DUPLICATE_TERM);
            }
            if (!activeTermsById.containsKey(consent.termId())) {
                throw new GeneralException(CompanySignupErrorCode.INVALID_TERM);
            }
        }
        for (Term term : activeTerms) {
            if (term.isRequiredForSignup() && !Boolean.TRUE.equals(submittedConsents.get(term.getId()))) {
                throw new GeneralException(CompanySignupErrorCode.REQUIRED_TERM_NOT_AGREED);
            }
        }

        Company company = Company.builder()
                .businessNumber(businessNumber)
                .loginId(request.loginId())
                .password(passwordEncoder.encode(request.password()))
                .companyName(request.companyName())
                .ceoName(request.ceoName())
                .industry(request.industry())
                .postalCode(request.postalCode())
                .address(request.address())
                .addressDetail(request.addressDetail())
                .contactName(request.contactName())
                .contactDepartmentPosition(request.contactDepartmentPosition())
                .contactPhone(request.contactPhone())
                .contactEmail(request.contactEmail())
                .orderProgressEmail(request.notificationPreferences().orderProgressEmail())
                .orderProgressSms(request.notificationPreferences().orderProgressSms())
                .supplyChainRiskEmail(request.notificationPreferences().supplyChainRiskEmail())
                .supplyChainRiskSms(request.notificationPreferences().supplyChainRiskSms())
                .status(CompanyStatus.PENDING)
                .locked(false)
                .build();
        try {
            companyRepository.saveAndFlush(company);
        } catch (DataIntegrityViolationException e) {
            throw new GeneralException(CompanySignupErrorCode.SIGNUP_CONFLICT);
        }
        List<CompanyTerm> companyTerms = request.consents().stream()
                .map(consent -> CompanyTerm.builder()
                        .company(company)
                        .term(activeTermsById.get(consent.termId()))
                        .agreed(consent.agreed())
                        .build())
                .toList();
        companyTermRepository.saveAll(companyTerms);
        // 대금 수령 계좌: 생산자금 한도 신청은 이 기업의 가장 최근 계좌를 쓴다.
        accountRepository.save(Account.builder().bankCode(bankCode).accountCode(accountCode).company(company).build());
        return new CompanySignupResponse(company.getId(), company.getLoginId(), company.getCompanyName(),
                company.getBusinessNumber(), company.getCreatedAt(), company.getStatus());
    }
}
