package wonit.chainone.backend.domain.company.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.dto.request.CreditInfoUpdateRequest;
import wonit.chainone.backend.domain.company.dto.response.CreditInfoLogResponse;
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

    /** 최신 credit_info를 고르는 기준. 정보 기준일이 늦을수록, 같으면 id가 클수록 최신입니다. */
    private static final Comparator<CreditInfo> LATEST_FIRST_ORDER = Comparator
            .comparing(CreditInfo::getBaseDate, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(CreditInfo::getId);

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
        CreditInfo previous = creditInfoRepository.findTopByCompanyIdOrderByBaseDateDescIdDesc(companyId).orElse(null);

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

    /**
     * [R0320] 기업 심사 정보 수정 이력. log의 UPDATE_CREDIT_INFO 기록을 최근 순으로 돌려줍니다.
     * 수정 내용은 log.target_id(수정으로 생긴 credit_info)와 같은 기업의 직전 credit_info를 비교해 만듭니다.
     */
    public List<CreditInfoLogResponse> getCreditInfoLogs(String companyName, String employeeName,
                                                         String from, String to) {
        LocalDate fromDate = parseDate(from);
        LocalDate toDate = parseDate(to);
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new GeneralException(CreditInfoErrorCode.INVALID_LOG_DATE_RANGE);
        }

        List<Log> logs = logRepository.searchByActionType(
                LogActionType.UPDATE_CREDIT_INFO,
                isBlank(companyName) ? null : companyName.trim(),
                isBlank(employeeName) ? null : employeeName.trim(),
                fromDate == null ? null : fromDate.atStartOfDay(),
                toDate == null ? null : toDate.plusDays(1).atStartOfDay());
        if (logs.isEmpty()) {
            return List.of();
        }

        Map<Long, List<CreditInfo>> creditInfosByCompany = new HashMap<>();
        List<Long> companyIds = logs.stream().map(log -> log.getCompany().getId()).distinct().toList();
        for (CreditInfo creditInfo : creditInfoRepository.findByCompanyIdInOrderByIdAsc(companyIds)) {
            creditInfosByCompany.computeIfAbsent(creditInfo.getCompany().getId(), id -> new ArrayList<>())
                    .add(creditInfo);
        }

        return logs.stream()
                .map(log -> toLogResponse(log, creditInfosByCompany.getOrDefault(log.getCompany().getId(), List.of())))
                .toList();
    }

    private CreditInfoLogResponse toLogResponse(Log log, List<CreditInfo> companyCreditInfos) {
        CreditInfo after = companyCreditInfos.stream()
                .filter(creditInfo -> creditInfo.getId().equals(log.getTargetId()))
                .findFirst()
                .orElse(null);
        // 비교 대상은 수정 직전에 최신이던 줄이다. 수정 API와 같은 기준(정보 기준일, 같으면 id)으로,
        // 수정으로 생긴 줄보다 먼저 저장된 줄 중에서 고른다. id만 보면 예전 기준일 자료와 비교될 수 있다.
        CreditInfo before = companyCreditInfos.stream()
                .filter(creditInfo -> log.getTargetId() != null && creditInfo.getId() < log.getTargetId())
                .max(LATEST_FIRST_ORDER)
                .orElse(null);
        return new CreditInfoLogResponse(
                log.getId(),
                log.getCreatedAt(),
                log.getCompany().getId(),
                log.getCompany().getCompanyName(),
                log.getEmployee() == null ? null : log.getEmployee().getName(),
                CreditInfoChangeFormatter.describe(after == null ? null : before, after),
                log.getReason());
    }

    private LocalDate parseDate(String date) {
        if (isBlank(date)) {
            return null;
        }
        try {
            return LocalDate.parse(date.trim());
        } catch (DateTimeParseException e) {
            throw new GeneralException(CreditInfoErrorCode.INVALID_LOG_DATE);
        }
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
                // 수정은 같은 기준일 정보를 고치는 것이므로 직전 줄의 기준일을 그대로 쓴다.
                // 기준일이 같으면 id가 큰 새 줄이 최신으로 잡힌다. 직전 줄이 없으면 오늘을 기준일로 둔다.
                .baseDate(hasPrevious && previous.getBaseDate() != null ? previous.getBaseDate() : LocalDate.now())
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
