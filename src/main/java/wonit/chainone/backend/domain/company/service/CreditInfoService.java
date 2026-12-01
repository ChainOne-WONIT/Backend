package wonit.chainone.backend.domain.company.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.dto.response.CreditInfoResponse;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.exception.CreditInfoErrorCode;
import wonit.chainone.backend.domain.company.repository.CreditInfoRepository;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CreditInfoService {
    private final CreditInfoRepository creditInfoRepository;
    private final GradeRepository gradeRepository;

    /** 화면의 플래그 검색 조건. DB에 저장하지 않고 검색 조건을 만들 때만 씁니다. */
    private enum CreditInfoFlag {
        DELINQUENCY,
        TAX_ARREARS,
        BANKRUPTCY
    }

    public List<CreditInfoResponse> getCreditInfos(String companyName, String gradeStatus, String flag) {
        GradeStatus gradeFilter = parseGradeStatus(gradeStatus);
        CreditInfoFlag flagFilter = parseFlag(flag);
        String nameFilter = isBlank(companyName) ? null : companyName.trim();

        List<CreditInfo> creditInfos = creditInfoRepository.searchLatest(nameFilter, gradeFilter,
                flagFilter == CreditInfoFlag.DELINQUENCY,
                flagFilter == CreditInfoFlag.TAX_ARREARS,
                flagFilter == CreditInfoFlag.BANKRUPTCY);
        if (creditInfos.isEmpty()) {
            return List.of();
        }
        Map<Long, Grade> latestGrades = findLatestGrades(creditInfos);

        return creditInfos.stream()
                .map(creditInfo -> CreditInfoResponse.of(creditInfo,
                        latestGrades.get(creditInfo.getCompany().getId())))
                .toList();
    }

    private Map<Long, Grade> findLatestGrades(List<CreditInfo> creditInfos) {
        List<Long> companyIds = creditInfos.stream()
                .map(creditInfo -> creditInfo.getCompany().getId())
                .toList();
        return gradeRepository.findLatestByCompanyIds(companyIds).stream()
                .collect(Collectors.toMap(grade -> grade.getCompany().getId(), Function.identity(),
                        (first, second) -> first));
    }

    private GradeStatus parseGradeStatus(String gradeStatus) {
        if (isBlank(gradeStatus)) {
            return null;
        }
        try {
            return GradeStatus.valueOf(gradeStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new GeneralException(CreditInfoErrorCode.INVALID_GRADE_STATUS);
        }
    }

    private CreditInfoFlag parseFlag(String flag) {
        if (isBlank(flag)) {
            return null;
        }
        try {
            return CreditInfoFlag.valueOf(flag.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new GeneralException(CreditInfoErrorCode.INVALID_CREDIT_INFO_FLAG);
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
