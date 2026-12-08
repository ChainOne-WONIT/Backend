package wonit.chainone.backend.domain.company.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import wonit.chainone.backend.domain.company.dto.request.CreditInfoUpdateRequest;
import wonit.chainone.backend.domain.company.dto.response.CreditInfoLogResponse;
import wonit.chainone.backend.domain.company.dto.response.CreditInfoResponse;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.enums.AlertStage;
import wonit.chainone.backend.domain.company.exception.CreditInfoErrorCode;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.trade.repository.CreditInfoRepository;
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

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, transactionManager = "tradeTransactionManager")
public class CreditInfoService {
    private final CreditInfoRepository creditInfoRepository;
    private final GradeRepository gradeRepository;
    private final CompanyRepository companyRepository;
    private final EmployeeRepository employeeRepository;
    private final LogRepository logRepository;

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

        List<CreditInfo> creditInfos = creditInfoRepository.searchLatest(
                flagFilter == CreditInfoFlag.DELINQUENCY,
                flagFilter == CreditInfoFlag.TAX_ARREARS,
                flagFilter == CreditInfoFlag.BANKRUPTCY);
        if (creditInfos.isEmpty()) {
            return List.of();
        }
        Map<Long, Grade> latestGrades = findLatestGrades(creditInfos);
        Map<Long, Company> companies = companyRepository.findAllById(
                        creditInfos.stream().map(CreditInfo::getCompanyId).distinct().toList()).stream()
                .collect(Collectors.toMap(Company::getId, Function.identity()));

        return creditInfos.stream()
                .filter(creditInfo -> companies.containsKey(creditInfo.getCompanyId()))
                .filter(creditInfo -> nameFilter == null || companies.get(creditInfo.getCompanyId())
                        .getCompanyName().toLowerCase(Locale.ROOT).contains(nameFilter.toLowerCase(Locale.ROOT)))
                .filter(creditInfo -> gradeFilter == null
                        || AlertStage.gradeOf(companies.get(creditInfo.getCompanyId()).getAlertCode()) == gradeFilter)
                .map(creditInfo -> CreditInfoResponse.of(creditInfo,
                        companies.get(creditInfo.getCompanyId()), latestGrades.get(creditInfo.getCompanyId())))
                .toList();
    }

    /**
     * [R0311] 기업 심사 정보 수정.
     * 기존 줄을 고치지 않고 credit_info에 새 줄을 추가하며, 보내지 않은 값은 직전 줄 값을 그대로 씁니다.
     * 수정 사유는 log에 UPDATE_CREDIT_INFO로 남기고, target_id에는 새 credit_info id를 넣습니다.
     */
    @Transactional(transactionManager = "tradeTransactionManager")
    public CreditInfoResponse updateCreditInfo(Long companyId, Long employeeId, CreditInfoUpdateRequest request) {
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new GeneralException(CreditInfoErrorCode.COMPANY_NOT_FOUND));
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new GeneralException(CreditInfoErrorCode.EMPLOYEE_NOT_FOUND));
        CreditInfo previous = creditInfoRepository.findTopByCompanyIdOrderByIdDesc(companyId).orElse(null);

        CreditInfo saved = creditInfoRepository.save(nextCreditInfo(company, previous, request));
        Log successLog = Log.builder()
                .actionType(LogActionType.UPDATE_CREDIT_INFO)
                .outcome(LogOutcome.SUCCESS)
                .reason(request.reason().trim())
                .targetId(saved.getId())
                .company(company)
                .employee(employee)
                .build();

        Grade latestGrade = findLatestGrades(List.of(saved)).get(companyId);
        saveLogAfterTradeCommit(successLog);
        return CreditInfoResponse.of(saved, company, latestGrade);
    }

    /**
     * credit_info(trade DB)와 log(RDS)는 한 트랜잭션으로 묶이지 않습니다.
     * 성공 기록이 롤백된 신용정보를 가리키지 않도록, trade 트랜잭션이 커밋된 뒤에만 log를 저장합니다.
     * 커밋 뒤 log 저장이 실패하면 신용정보는 이미 저장된 상태이므로, 응답은 그대로 두고 보정용 오류 로그를 남깁니다.
     */
    private void saveLogAfterTradeCommit(Log successLog) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            logRepository.save(successLog);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    logRepository.save(successLog);
                } catch (RuntimeException e) {
                    log.error("UPDATE_CREDIT_INFO log was not saved after trade commit: creditInfoId={}, companyId={}, "
                                    + "employeeId={}", successLog.getTargetId(), successLog.getCompany().getId(),
                            successLog.getEmployee().getId(), e);
                }
            }
        });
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
            creditInfosByCompany.computeIfAbsent(creditInfo.getCompanyId(), id -> new ArrayList<>())
                    .add(creditInfo);
        }

        return logs.stream()
                .map(log -> toLogResponse(log, creditInfosByCompany.getOrDefault(log.getCompany().getId(), List.of())))
                .toList();
    }

    private CreditInfoLogResponse toLogResponse(Log log, List<CreditInfo> companyCreditInfos) {
        // 비교 대상은 수정 직전에 최신이던 줄, 즉 수정으로 생긴 줄 바로 앞에 저장된 같은 기업의 줄이다.
        CreditInfo after = null;
        CreditInfo before = null;
        for (CreditInfo creditInfo : companyCreditInfos) {
            if (creditInfo.getId().equals(log.getTargetId())) {
                after = creditInfo;
                break;
            }
            before = creditInfo;
        }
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
                .map(CreditInfo::getCompanyId)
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
