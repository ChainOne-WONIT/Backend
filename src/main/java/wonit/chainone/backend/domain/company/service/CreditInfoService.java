package wonit.chainone.backend.domain.company.service;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.dto.request.CreditInfoUpdateRequest;
import wonit.chainone.backend.domain.company.dto.response.CreditInfoResponse;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.exception.CreditInfoErrorCode;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.company.repository.CreditInfoRepository;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CreditInfoService {
    private final CreditInfoRepository creditInfoRepository;
    private final GradeRepository gradeRepository;
    private final CompanyRepository companyRepository;
    private final EmployeeRepository employeeRepository;
    private final LogRepository logRepository;

    /** 화면의 플래그 검색 조건. DB에 저장하지 않고 목록을 거를 때만 씁니다. */
    private enum CreditInfoFlag {
        DELINQUENCY,
        TAX_ARREARS,
        BANKRUPTCY
    }

    public List<CreditInfoResponse> getCreditInfos(String companyName, String gradeStatus, String flag) {
        GradeStatus gradeFilter = parseGradeStatus(gradeStatus);
        CreditInfoFlag flagFilter = parseFlag(flag);
        String nameFilter = isBlank(companyName) ? null : companyName.trim();

        List<CreditInfo> creditInfos = creditInfoRepository.findLatestByCompanyName(nameFilter);
        if (creditInfos.isEmpty()) {
            return List.of();
        }
        Map<Long, Grade> latestGrades = findLatestGrades(creditInfos);

        return creditInfos.stream()
                .map(creditInfo -> CreditInfoResponse.of(creditInfo,
                        latestGrades.get(creditInfo.getCompany().getId())))
                .filter(response -> gradeFilter == null || gradeFilter == response.gradeStatus())
                .filter(response -> flagFilter == null || hasFlag(response, flagFilter))
                .toList();
    }

    /**
     * [R0311] 기업 심사 정보 수정.
     * 기존 줄을 고치지 않고 credit_info에 새 줄을 추가하며, 보내지 않은 값은 직전 줄 값을 그대로 씁니다.
     * 수정 사유는 log에 UPDATE_CREDIT_INFO로 남기고, target_id에는 새 credit_info id를 넣습니다.
     */
    @Transactional
    public CreditInfoResponse updateCreditInfo(Long companyId, Long employeeId, CreditInfoUpdateRequest request) {
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new GeneralException(CreditInfoErrorCode.COMPANY_NOT_FOUND));
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new GeneralException(CreditInfoErrorCode.EMPLOYEE_NOT_FOUND));
        CreditInfo previous = creditInfoRepository.findTopByCompanyIdOrderByIdDesc(companyId).orElse(null);

        CreditInfo saved = creditInfoRepository.save(nextCreditInfo(company, previous, request));
        logRepository.save(Log.builder()
                .actionType(LogActionType.UPDATE_CREDIT_INFO)
                .outcome(LogOutcome.SUCCESS)
                .reason(request.reason().trim())
                .targetId(saved.getId())
                .company(company)
                .employee(employee)
                .build());

        Grade latestGrade = findLatestGrades(List.of(saved)).get(companyId);
        return CreditInfoResponse.of(saved, latestGrade);
    }

    private CreditInfo nextCreditInfo(Company company, CreditInfo previous, CreditInfoUpdateRequest request) {
        boolean hasPrevious = previous != null;
        Boolean hasBankruptcy = hasPrevious ? previous.getHasBankruptcy() : null;
        Boolean hasRehabilitation = hasPrevious ? previous.getHasRehabilitation() : null;
        // 화면은 부도·회생을 한 칸으로 고친다. "없음"이면 둘 다 false, "있음"이면 부도를 true로 둔다.
        if (request.hasBankruptcy() != null) {
            hasBankruptcy = request.hasBankruptcy();
            if (!request.hasBankruptcy()) {
                hasRehabilitation = false;
            }
        }
        return CreditInfo.builder()
                .company(company)
                .businessYears(valueOrPrevious(request.businessYears(), hasPrevious ? previous.getBusinessYears() : null))
                .revenue(valueOrPrevious(request.revenue(), hasPrevious ? previous.getRevenue() : null))
                .totalLiabilities(valueOrPrevious(request.totalLiabilities(),
                        hasPrevious ? previous.getTotalLiabilities() : null))
                .totalEquity(valueOrPrevious(request.totalEquity(), hasPrevious ? previous.getTotalEquity() : null))
                .hasDelinquency(valueOrPrevious(request.hasDelinquency(),
                        hasPrevious ? previous.getHasDelinquency() : null))
                .hasTaxArrears(valueOrPrevious(request.hasTaxArrears(),
                        hasPrevious ? previous.getHasTaxArrears() : null))
                .hasBankruptcy(hasBankruptcy)
                .hasRehabilitation(hasRehabilitation)
                // 화면에서 고치지 않는 값은 직전 줄 값을 그대로 옮긴다.
                .delinquencyCount(hasPrevious ? previous.getDelinquencyCount() : null)
                .alertLevel(hasPrevious ? previous.getAlertLevel() : null)
                .totalAssets(hasPrevious ? previous.getTotalAssets() : null)
                .currentAssets(hasPrevious ? previous.getCurrentAssets() : null)
                .cash(hasPrevious ? previous.getCash() : null)
                .receivableAccounts(hasPrevious ? previous.getReceivableAccounts() : null)
                .inventories(hasPrevious ? previous.getInventories() : null)
                .currentLiabilities(hasPrevious ? previous.getCurrentLiabilities() : null)
                .accountsPayable(hasPrevious ? previous.getAccountsPayable() : null)
                .selling(hasPrevious ? previous.getSelling() : null)
                .costOfSales(hasPrevious ? previous.getCostOfSales() : null)
                .build();
    }

    private <T> T valueOrPrevious(T value, T previousValue) {
        return value != null ? value : previousValue;
    }

    private Map<Long, Grade> findLatestGrades(List<CreditInfo> creditInfos) {
        List<Long> companyIds = creditInfos.stream()
                .map(creditInfo -> creditInfo.getCompany().getId())
                .toList();
        Map<Long, Grade> latestGrades = new HashMap<>();
        // 최신 순으로 정렬되어 있으므로 기업마다 처음 나온 등급이 가장 최근 등급입니다.
        for (Grade grade : gradeRepository.findByCompanyIdInOrderByCalculatedAtDescIdDesc(companyIds)) {
            latestGrades.putIfAbsent(grade.getCompany().getId(), grade);
        }
        return latestGrades;
    }

    private boolean hasFlag(CreditInfoResponse response, CreditInfoFlag flag) {
        return switch (flag) {
            case DELINQUENCY -> response.hasDelinquency();
            case TAX_ARREARS -> response.hasTaxArrears();
            case BANKRUPTCY -> response.hasBankruptcy();
        };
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
