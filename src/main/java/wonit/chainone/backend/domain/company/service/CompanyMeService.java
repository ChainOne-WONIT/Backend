package wonit.chainone.backend.domain.company.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.dto.response.CompanyMeResponse;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;
import wonit.chainone.backend.domain.term.repository.CompanyTermRepository;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@RequiredArgsConstructor
public class CompanyMeService {
    private final CompanyRepository companyRepository;
    private final CompanyTermRepository companyTermRepository;

    /** 로그인한 기업의 기업 정보, 약관 동의 현황, 계정 정보를 조회한다. */
    @Transactional(readOnly = true)
    public CompanyMeResponse getMe(Long companyId) {
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new GeneralException(GeneralErrorCode.USER_NOT_FOUND));
        List<CompanyMeResponse.TermItem> terms = companyTermRepository.findAllWithTermByCompanyId(companyId).stream()
                .map(CompanyMeService::toTermItem)
                .toList();
        // 최근 접속일과 비밀번호 변경일은 저장하는 칼럼이 없어 null로 내려준다. (명세서 "확인 필요")
        return new CompanyMeResponse(company.getId(), company.getCompanyName(), company.getBusinessNumber(),
                company.getCeoName(), industryLabel(company), company.getAddress(), company.getContactEmail(),
                terms, company.getLoginId(), null, null);
    }

    // 업종은 화면에 보이는 한글 이름으로 내려준다.
    private static String industryLabel(Company company) {
        return company.getIndustry() == null ? null : company.getIndustry().getLabel();
    }

    private static CompanyMeResponse.TermItem toTermItem(CompanyTerm companyTerm) {
        return new CompanyMeResponse.TermItem(
                companyTerm.getTerm().getId(),
                companyTerm.getTerm().getTermTitle(),
                Boolean.TRUE.equals(companyTerm.getTerm().getRequired()),
                companyTerm.getAgreed(),
                companyTerm.getUpdatedAt());
    }
}
