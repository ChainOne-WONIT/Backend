package wonit.chainone.backend.domain.term.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.term.dto.response.TermConsentResponse;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.exception.TermErrorCode;
import wonit.chainone.backend.domain.term.repository.CompanyTermRepository;
import wonit.chainone.backend.domain.term.repository.TermRepository;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@RequiredArgsConstructor
public class CompanyTermService {
    private final TermRepository termRepository;
    private final CompanyTermRepository companyTermRepository;
    private final CompanyRepository companyRepository;

    /** 선택 약관의 동의를 바꾼다. 필수 약관은 바꿀 수 없다. */
    @Transactional
    public TermConsentResponse changeConsent(Long companyId, Long termId, boolean agreed) {
        Term term = termRepository.findById(termId)
                .filter(found -> Boolean.TRUE.equals(found.getActive()))
                .orElseThrow(() -> new GeneralException(TermErrorCode.TERM_NOT_FOUND));
        if (term.isRequiredForSignup()) {
            throw new GeneralException(TermErrorCode.REQUIRED_TERM_NOT_CHANGEABLE);
        }
        CompanyTerm companyTerm = companyTermRepository.findByCompanyIdAndTermId(companyId, termId)
                .orElseGet(() -> newConsent(companyId, term));
        companyTerm.changeAgreed(agreed);
        // updatedAt은 flush 시점에 채워지므로 바로 읽기 위해 즉시 저장한다.
        CompanyTerm saved = companyTermRepository.saveAndFlush(companyTerm);
        return new TermConsentResponse(term.getId(), saved.getAgreed(), saved.getUpdatedAt());
    }

    // 가입 이후 새로 생긴 선택 약관은 행이 없으므로 이때 만든다.
    private CompanyTerm newConsent(Long companyId, Term term) {
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new GeneralException(GeneralErrorCode.USER_NOT_FOUND));
        return CompanyTerm.builder().company(company).term(term).agreed(false).build();
    }
}
