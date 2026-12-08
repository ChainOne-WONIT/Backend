package wonit.chainone.backend.domain.company.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import wonit.chainone.backend.domain.company.dto.request.CreditInfoUpdateRequest;
import wonit.chainone.backend.domain.company.dto.response.CreditInfoLogResponse;
import wonit.chainone.backend.domain.company.dto.response.CreditInfoResponse;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.exception.CreditInfoErrorCode;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.trade.repository.CreditInfoRepository;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.GradeTriggerType;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class CreditInfoServiceTest {
    @Mock CreditInfoRepository creditInfoRepository;
    @Mock GradeRepository gradeRepository;
    @Mock CompanyRepository companyRepository;
    @Mock EmployeeRepository employeeRepository;
    @Mock LogRepository logRepository;
    @InjectMocks CreditInfoService service;

    @Test
    void returnsLatestCreditInfoWithLatestGrade() {
        Company company = company(4L, "동진산업(주)");
        company.updateAlertCode(75); // 등급은 AI 위험평가 점수로 정한다: 70점 이상 → EXCLUDED(위험)
        CreditInfo creditInfo = creditInfo(41L, company, false, true, false, false,
                new BigDecimal("3400000000"), new BigDecimal("1000000000"));
        when(creditInfoRepository.searchLatest(false, false, false)).thenReturn(List.of(creditInfo));
        when(companyRepository.findAllById(List.of(4L))).thenReturn(List.of(company));
        when(gradeRepository.findLatestByCompanyIds(List.of(4L))).thenReturn(List.of(
                grade(company, GradeStatus.EXCLUDED, "0.094000", LocalDateTime.of(2026, 11, 20, 9, 0))));

        List<CreditInfoResponse> result = service.getCreditInfos(null, null, null);

        assertEquals(1, result.size());
        CreditInfoResponse response = result.get(0);
        assertEquals(41L, response.creditInfoId());
        assertEquals(4L, response.companyId());
        assertEquals("동진산업(주)", response.companyName());
        assertEquals(GradeStatus.EXCLUDED, response.gradeStatus());
        assertEquals(new BigDecimal("0.094000"), response.defaultProbability());
        assertEquals(3, response.businessYears());
        assertEquals(new BigDecimal("900000000"), response.revenue());
        assertEquals(new BigDecimal("340.00"), response.debtRatio());
        assertEquals(false, response.hasDelinquency());
        assertEquals(true, response.hasTaxArrears());
        assertEquals(false, response.hasBankruptcy());
    }

    @Test
    void rehabilitationIsShownAsBankruptcyAndUnknownValuesStayNull() {
        Company company = company(7L, "청운테크");
        CreditInfo creditInfo = creditInfo(70L, company, null, null, null, true, null, BigDecimal.ZERO);
        when(creditInfoRepository.searchLatest(false, false, false)).thenReturn(List.of(creditInfo));
        when(companyRepository.findAllById(List.of(7L))).thenReturn(List.of(company));
        when(gradeRepository.findLatestByCompanyIds(List.of(7L))).thenReturn(List.of());

        CreditInfoResponse response = service.getCreditInfos(null, null, null).get(0);

        assertEquals(true, response.hasBankruptcy());
        assertNull(response.hasDelinquency());
        assertNull(response.hasTaxArrears());
        assertNull(response.debtRatio());
        assertNull(response.gradeStatus());
        assertNull(response.defaultProbability());
    }

    @Test
    void bankruptcyIsUnknownWhenOnlyOneSideIsChecked() {
        Company company = company(8L, "세림소재");
        CreditInfo creditInfo = creditInfo(80L, company, false, false, false, null, null, null);
        when(creditInfoRepository.searchLatest(false, false, false)).thenReturn(List.of(creditInfo));
        when(companyRepository.findAllById(List.of(8L))).thenReturn(List.of(company));
        when(gradeRepository.findLatestByCompanyIds(List.of(8L))).thenReturn(List.of());

        CreditInfoResponse response = service.getCreditInfos(null, null, null).get(0);

        assertNull(response.hasBankruptcy());
    }

    @Test
    void debtRatioIsNullWhenEquityIsNegative() {
        Company company = company(9L, "우진정공");
        CreditInfo creditInfo = creditInfo(90L, company, false, false, false, false,
                new BigDecimal("500000000"), new BigDecimal("-100000000"));
        when(creditInfoRepository.searchLatest(false, false, false)).thenReturn(List.of(creditInfo));
        when(companyRepository.findAllById(List.of(9L))).thenReturn(List.of(company));
        when(gradeRepository.findLatestByCompanyIds(List.of(9L))).thenReturn(List.of());

        CreditInfoResponse response = service.getCreditInfos(null, null, null).get(0);

        assertNull(response.debtRatio());
    }

    @Test
    void passesSearchConditionsToRepository() {
        when(creditInfoRepository.searchLatest(false, true, false))
                .thenReturn(List.of());

        List<CreditInfoResponse> result = service.getCreditInfos("  산업 ", "excluded", "TAX_ARREARS");

        assertTrue(result.isEmpty());
        verify(creditInfoRepository).searchLatest(false, true, false);
    }

    @Test
    void bankruptcyFlagIsPassedToRepository() {
        when(creditInfoRepository.searchLatest(false, false, true)).thenReturn(List.of());

        service.getCreditInfos(null, null, "bankruptcy");

        verify(creditInfoRepository).searchLatest(false, false, true);
    }

    @Test
    void emptyCreditInfoSkipsGradeQuery() {
        when(creditInfoRepository.searchLatest(false, false, false)).thenReturn(List.of());

        assertTrue(service.getCreditInfos("", " ", "").isEmpty());
        verify(gradeRepository, never()).findLatestByCompanyIds(anyList());
    }

    @Test
    void invalidGradeStatusThrowsBadRequest() {
        GeneralException exception = assertThrows(GeneralException.class,
                () -> service.getCreditInfos(null, "GOOD", null));

        assertEquals(CreditInfoErrorCode.INVALID_GRADE_STATUS, exception.getErrorCode());
        verify(creditInfoRepository, never()).searchLatest(anyBoolean(), anyBoolean(), anyBoolean());
    }

    @Test
    void invalidFlagThrowsBadRequest() {
        GeneralException exception = assertThrows(GeneralException.class,
                () -> service.getCreditInfos(null, null, "CLOSED"));

        assertEquals(CreditInfoErrorCode.INVALID_CREDIT_INFO_FLAG, exception.getErrorCode());
    }

    @Test
    void updateAddsNewRowKeepingUnsentValuesAndWritesLog() {
        Company company = company(4L, "동진산업(주)");
        company.updateAlertCode(75); // 등급은 AI 위험평가 점수로 정한다: 70점 이상 → EXCLUDED(위험)
        Employee employee = employee(7L);
        CreditInfo previous = creditInfo(41L, company, false, false, false, false,
                new BigDecimal("3400000000"), new BigDecimal("1000000000"));
        when(companyRepository.findById(4L)).thenReturn(Optional.of(company));
        when(employeeRepository.findById(7L)).thenReturn(Optional.of(employee));
        when(creditInfoRepository.findTopByCompanyIdOrderByIdDesc(4L)).thenReturn(Optional.of(previous));
        when(creditInfoRepository.save(any(CreditInfo.class))).thenAnswer(invocation -> {
            CreditInfo saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 42L);
            return saved;
        });
        when(gradeRepository.findLatestByCompanyIds(List.of(4L))).thenReturn(List.of(
                grade(company, GradeStatus.EXCLUDED, "0.094000", LocalDateTime.of(2026, 11, 20, 9, 0))));

        CreditInfoResponse response = service.updateCreditInfo(4L, 7L, new CreditInfoUpdateRequest(
                null, null, null, null, null, true, null, "  국세청 체납 확인 (11-20)  "));

        assertEquals(42L, response.creditInfoId());
        assertTrue(response.hasTaxArrears());
        assertEquals(3, response.businessYears());
        assertEquals(new BigDecimal("900000000"), response.revenue());
        assertEquals(new BigDecimal("340.00"), response.debtRatio());
        assertEquals(GradeStatus.EXCLUDED, response.gradeStatus());

        ArgumentCaptor<Log> logCaptor = ArgumentCaptor.forClass(Log.class);
        verify(logRepository).save(logCaptor.capture());
        Log log = logCaptor.getValue();
        assertEquals(LogActionType.UPDATE_CREDIT_INFO, log.getActionType());
        assertEquals(LogOutcome.SUCCESS, log.getOutcome());
        assertEquals("국세청 체납 확인 (11-20)", log.getReason());
        assertEquals(42L, log.getTargetId());
        assertEquals(company, log.getCompany());
        assertEquals(employee, log.getEmployee());
    }

    @Test
    void updateInTradeTransactionWritesLogOnlyAfterCommit() {
        Company company = company(4L, "동진산업(주)");
        when(companyRepository.findById(4L)).thenReturn(Optional.of(company));
        when(employeeRepository.findById(7L)).thenReturn(Optional.of(employee(7L)));
        when(creditInfoRepository.findTopByCompanyIdOrderByIdDesc(4L)).thenReturn(Optional.empty());
        when(creditInfoRepository.save(any(CreditInfo.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(gradeRepository.findLatestByCompanyIds(List.of(4L))).thenReturn(List.of());

        TransactionSynchronizationManager.initSynchronization();
        try {
            service.updateCreditInfo(4L, 7L, new CreditInfoUpdateRequest(
                    1, null, null, null, null, null, null, "사유"));
            // trade 트랜잭션이 끝나기 전에는 RDS에 성공 기록을 남기지 않는다 (롤백되면 그대로 사라진다)
            verify(logRepository, never()).save(any());

            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
            verify(logRepository).save(any(Log.class));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void updateOverwritesFinancialValuesAndClearsBankruptcyAndRehabilitation() {
        Company company = company(2L, "청운테크(주)");
        CreditInfo previous = creditInfo(20L, company, true, false, false, true,
                new BigDecimal("1900000000"), new BigDecimal("1000000000"));
        when(companyRepository.findById(2L)).thenReturn(Optional.of(company));
        when(employeeRepository.findById(7L)).thenReturn(Optional.of(employee(7L)));
        when(creditInfoRepository.findTopByCompanyIdOrderByIdDesc(2L)).thenReturn(Optional.of(previous));
        when(creditInfoRepository.save(any(CreditInfo.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(gradeRepository.findLatestByCompanyIds(List.of(2L))).thenReturn(List.of());

        CreditInfoResponse response = service.updateCreditInfo(2L, 7L, new CreditInfoUpdateRequest(
                8, new BigDecimal("2500000000"), new BigDecimal("2100000000"), new BigDecimal("1000000000"),
                false, null, false, "3분기 재무제표 반영"));

        ArgumentCaptor<CreditInfo> saved = ArgumentCaptor.forClass(CreditInfo.class);
        verify(creditInfoRepository).save(saved.capture());
        assertEquals(8, saved.getValue().getBusinessYears());
        assertFalse(saved.getValue().getHasDelinquency());
        assertFalse(saved.getValue().getHasBankruptcy());
        assertFalse(saved.getValue().getHasRehabilitation());
        assertEquals(new BigDecimal("210.00"), response.debtRatio());
        assertFalse(response.hasBankruptcy());
        assertNull(response.gradeStatus());
    }

    @Test
    void updateWithoutPreviousRowUsesOnlyRequestValues() {
        Company company = company(5L, "신규기업");
        when(companyRepository.findById(5L)).thenReturn(Optional.of(company));
        when(employeeRepository.findById(7L)).thenReturn(Optional.of(employee(7L)));
        when(creditInfoRepository.findTopByCompanyIdOrderByIdDesc(5L)).thenReturn(Optional.empty());
        when(creditInfoRepository.save(any(CreditInfo.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(gradeRepository.findLatestByCompanyIds(List.of(5L))).thenReturn(List.of());

        CreditInfoResponse response = service.updateCreditInfo(5L, 7L, new CreditInfoUpdateRequest(
                1, null, null, null, null, null, null, "첫 입력"));

        assertEquals(1, response.businessYears());
        assertNull(response.revenue());
        assertNull(response.debtRatio());
        // 직전 줄도 요청 값도 없으면 미확인(null)이다.
        assertNull(response.hasDelinquency());
    }

    @Test
    void updateUnknownCompanyThrowsNotFound() {
        when(companyRepository.findById(99L)).thenReturn(Optional.empty());

        GeneralException exception = assertThrows(GeneralException.class,
                () -> service.updateCreditInfo(99L, 7L, new CreditInfoUpdateRequest(
                        null, null, null, null, true, null, null, "사유")));

        assertEquals(CreditInfoErrorCode.COMPANY_NOT_FOUND, exception.getErrorCode());
        verify(creditInfoRepository, never()).save(any());
        verify(logRepository, never()).save(any());
    }

    @Test
    void logsDescribeChangeAgainstPreviousRow() {
        Company dongjin = company(4L, "동진산업(주)");
        Company ace = company(1L, "에이스정밀(주)");
        CreditInfo dongjinOld = creditInfo(41L, dongjin, false, false, false, false, null, null);
        CreditInfo dongjinNew = creditInfo(42L, dongjin, false, true, false, false, null, null);
        CreditInfo aceFirst = creditInfo(10L, ace, false, false, false, false, null, null);
        Log dongjinLog = log(118L, dongjin, employee(7L), 42L, "국세청 체납 확인 (11-20)",
                LocalDateTime.of(2026, 11, 20, 9, 31));
        Log aceLog = log(104L, ace, employee(7L), 10L, "최초 등록", LocalDateTime.of(2026, 11, 12, 14, 10));
        when(logRepository.searchByActionType(LogActionType.UPDATE_CREDIT_INFO, "동", null, null, null))
                .thenReturn(List.of(dongjinLog, aceLog));
        when(creditInfoRepository.findByCompanyIdInOrderByIdAsc(List.of(4L, 1L)))
                .thenReturn(List.of(aceFirst, dongjinOld, dongjinNew));

        List<CreditInfoLogResponse> result = service.getCreditInfoLogs(" 동 ", "", null, " ");

        assertEquals(2, result.size());
        CreditInfoLogResponse first = result.get(0);
        assertEquals(118L, first.logId());
        assertEquals(LocalDateTime.of(2026, 11, 20, 9, 31), first.createdAt());
        assertEquals(4L, first.companyId());
        assertEquals("동진산업(주)", first.companyName());
        assertEquals("김하늘", first.employeeName());
        assertEquals("세금 체납 없음 → 있음", first.content());
        assertEquals("국세청 체납 확인 (11-20)", first.reason());
        assertEquals("최초 입력", result.get(1).content());
    }

    @Test
    void logsDateRangeIncludesWholeEndDay() {
        when(logRepository.searchByActionType(eq(LogActionType.UPDATE_CREDIT_INFO), isNull(), eq("김하늘"),
                eq(LocalDateTime.of(2026, 11, 1, 0, 0)), eq(LocalDateTime.of(2026, 12, 1, 0, 0))))
                .thenReturn(List.of());

        assertTrue(service.getCreditInfoLogs(null, "김하늘", "2026-11-01", "2026-11-30").isEmpty());
        verify(creditInfoRepository, never()).findByCompanyIdInOrderByIdAsc(any());
    }

    @Test
    void logsWithWrongDateFormatThrowsBadRequest() {
        GeneralException exception = assertThrows(GeneralException.class,
                () -> service.getCreditInfoLogs(null, null, "2026/11/01", null));

        assertEquals(CreditInfoErrorCode.INVALID_LOG_DATE, exception.getErrorCode());
    }

    @Test
    void logsWithReversedDateRangeThrowsBadRequest() {
        GeneralException exception = assertThrows(GeneralException.class,
                () -> service.getCreditInfoLogs(null, null, "2026-11-30", "2026-11-01"));

        assertEquals(CreditInfoErrorCode.INVALID_LOG_DATE_RANGE, exception.getErrorCode());
        verify(logRepository, never()).searchByActionType(any(), any(), any(), any(), any());
    }

    private Log log(Long id, Company company, Employee employee, Long targetId, String reason, LocalDateTime createdAt) {
        Log log = Log.builder()
                .actionType(LogActionType.UPDATE_CREDIT_INFO)
                .outcome(LogOutcome.SUCCESS)
                .reason(reason)
                .targetId(targetId)
                .company(company)
                .employee(employee)
                .build();
        ReflectionTestUtils.setField(log, "id", id);
        ReflectionTestUtils.setField(log, "createdAt", createdAt);
        return log;
    }

    private Employee employee(Long id) {
        Employee employee = Employee.builder().employeeNumber("review01").name("김하늘").role(EmployeeRole.REVIEWER).build();
        ReflectionTestUtils.setField(employee, "id", id);
        return employee;
    }

    private Company company(Long id, String name) {
        Company company = Company.builder().companyName(name).build();
        ReflectionTestUtils.setField(company, "id", id);
        return company;
    }

    private CreditInfo creditInfo(Long id, Company company, Boolean hasDelinquency, Boolean hasTaxArrears,
                                  Boolean hasBankruptcy, Boolean hasRehabilitation,
                                  BigDecimal totalLiabilities, BigDecimal totalEquity) {
        CreditInfo creditInfo = CreditInfo.builder()
                .company(company)
                .hasDelinquency(hasDelinquency)
                .hasTaxArrears(hasTaxArrears)
                .hasBankruptcy(hasBankruptcy)
                .hasRehabilitation(hasRehabilitation)
                .businessYears(3)
                .revenue(new BigDecimal("900000000"))
                .totalLiabilities(totalLiabilities)
                .totalEquity(totalEquity)
                .build();
        ReflectionTestUtils.setField(creditInfo, "id", id);
        return creditInfo;
    }

    private Grade grade(Company company, GradeStatus status, String defaultProbability, LocalDateTime calculatedAt) {
        return Grade.builder()
                .company(company)
                .gradeStatus(status)
                .defaultProbability(new BigDecimal(defaultProbability))
                .calculatedAt(calculatedAt)
                .triggerType(GradeTriggerType.MONTHLY)
                .build();
    }
}
