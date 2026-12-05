package wonit.chainone.backend.domain.company.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@RequiredArgsConstructor
public class CompanyPasswordService {
    private final CompanyRepository companyRepository;
    private final PasswordEncoder passwordEncoder;

    /** 현재 비밀번호를 확인한 뒤 새 비밀번호로 바꾼다. */
    @Transactional
    public void changePassword(Long companyId, String currentPassword, String newPassword) {
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new GeneralException(GeneralErrorCode.USER_NOT_FOUND));
        if (!passwordEncoder.matches(currentPassword, company.getPassword())) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER, "현재 비밀번호가 일치하지 않습니다.");
        }
        company.changePassword(passwordEncoder.encode(newPassword));
    }
}
