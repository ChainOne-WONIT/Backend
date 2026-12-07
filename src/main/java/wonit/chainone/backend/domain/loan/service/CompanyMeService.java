package wonit.chainone.backend.domain.loan.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.Consent;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.MyAccount;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.MyCompany;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.MyInfo;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.PayoutAccount;
import wonit.chainone.backend.domain.loan.exception.CompanyFundErrorCode;
import wonit.chainone.backend.domain.loan.repository.CompanyFundQueryRepository;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.repository.CompanyTermRepository;
import wonit.chainone.backend.domain.term.repository.TermRepository;
import wonit.chainone.backend.global.exception.GeneralException;

/**
 * 기업 "내 정보": 회사 정보, 약관 동의, 계정. 선택 동의(금융거래정보·신용정보 제공)만 바꿀 수 있다.
 * 마지막 로그인·비밀번호 변경일은 아직 저장하지 않아 null이다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CompanyMeService {
    /** 약관 종류(term_type) → 화면 동의 키 */
    static final Map<String, String> CONSENT_KEYS = Map.of(
            "SERVICE_TERMS", "terms",
            "PRIVACY", "privacy",
            "PLATFORM_SHARE", "platformShare",
            "FINANCIAL_INFO", "financialInfo",
            "CREDIT_INFO", "creditInfo");

    private final CompanyRepository companyRepository;
    private final CompanyFundQueryRepository fundRepository;
    private final CompanyTermRepository companyTermRepository;
    private final TermRepository termRepository;

    public MyInfo me(Long companyId) {
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new GeneralException(CompanyFundErrorCode.COMPANY_NOT_FOUND));
        String address = company.getAddress() == null ? null
                : company.getAddressDetail() == null ? company.getAddress()
                : company.getAddress() + " " + company.getAddressDetail();
        return new MyInfo(
                new MyCompany(company.getCompanyName(), company.getBusinessNumber(), company.getCeoName(),
                        company.getIndustry() == null ? null : company.getIndustry().getLabel(), address,
                        company.getContactEmail()),
                consents(companyId),
                new MyAccount(company.getLoginId(), "기업 회원", null, null),
                fundRepository.findAccounts(companyId).stream().findFirst()
                        .map(a -> new PayoutAccount(a.getBankCode(), a.getAccountCode())).orElse(null));
    }

    @Transactional
    public MyInfo updateConsent(Long companyId, Long termId, boolean agreed) {
        Term term = termRepository.findById(termId)
                .orElseThrow(() -> new GeneralException(CompanyFundErrorCode.TERM_NOT_FOUND));
        if (Boolean.TRUE.equals(term.getRequired())) {
            throw new GeneralException(CompanyFundErrorCode.REQUIRED_TERM);
        }
        CompanyTerm consent = fundRepository.findConsents(companyId).stream()
                .filter(item -> item.getTerm().getId().equals(termId)).findFirst().orElse(null);
        if (consent == null) {
            Company company = companyRepository.findById(companyId)
                    .orElseThrow(() -> new GeneralException(CompanyFundErrorCode.COMPANY_NOT_FOUND));
            companyTermRepository.save(CompanyTerm.builder().company(company).term(term).agreed(agreed).build());
        } else {
            consent.changeAgreement(agreed);
        }
        companyTermRepository.flush();
        return me(companyId);
    }

    /** 지금 쓰는 약관과, 지금은 안 쓰지만 이 기업이 동의 기록을 가진 약관 */
    private List<Consent> consents(Long companyId) {
        Map<Long, CompanyTerm> byTerm = new HashMap<>();
        fundRepository.findConsents(companyId).forEach(item -> byTerm.put(item.getTerm().getId(), item));
        List<Consent> result = new ArrayList<>();
        for (Term term : fundRepository.findActiveTerms()) {
            CompanyTerm consent = byTerm.remove(term.getId());
            result.add(consent(term, consent));
        }
        byTerm.values().forEach(consent -> result.add(consent(consent.getTerm(), consent)));
        return result;
    }

    private static Consent consent(Term term, CompanyTerm consent) {
        boolean agreed = consent != null && Boolean.TRUE.equals(consent.getAgreed());
        return new Consent(term.getId(), CONSENT_KEYS.get(term.getTermType()), term.getTermTitle(),
                Boolean.TRUE.equals(term.getRequired()), agreed,
                consent == null ? null : consent.getUpdatedAt() != null ? consent.getUpdatedAt() : consent.getCreatedAt());
    }
}
