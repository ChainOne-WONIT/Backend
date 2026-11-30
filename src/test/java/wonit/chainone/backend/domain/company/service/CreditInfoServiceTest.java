package wonit.chainone.backend.domain.company.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.company.dto.response.CreditInfoResponse;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.exception.CreditInfoErrorCode;
import wonit.chainone.backend.domain.company.repository.CreditInfoRepository;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.GradeTriggerType;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class CreditInfoServiceTest {
    @Mock CreditInfoRepository creditInfoRepository;
    @Mock GradeRepository gradeRepository;
    @InjectMocks CreditInfoService service;

    @Test
    void returnsLatestCreditInfoWithLatestGrade() {
        Company company = company(4L, "동진산업(주)");
        CreditInfo creditInfo = creditInfo(41L, company, false, true, false, false,
                new BigDecimal("3400000000"), new BigDecimal("1000000000"));
        when(creditInfoRepository.findLatestByCompanyName(null)).thenReturn(List.of(creditInfo));
        when(gradeRepository.findByCompanyIdInOrderByCalculatedAtDescIdDesc(List.of(4L))).thenReturn(List.of(
                grade(company, GradeStatus.EXCLUDED, "0.094000", LocalDateTime.of(2026, 11, 20, 9, 0)),
                grade(company, GradeStatus.WATCH, "0.053000", LocalDateTime.of(2026, 10, 1, 9, 0))));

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
        assertFalse(response.hasDelinquency());
        assertTrue(response.hasTaxArrears());
        assertFalse(response.closed());
        assertFalse(response.hasBankruptcy());
    }

    @Test
    void rehabilitationIsShownAsBankruptcyAndMissingValuesAreSafe() {
        Company company = company(7L, "청운테크");
        CreditInfo creditInfo = creditInfo(70L, company, null, null, null, true, null, BigDecimal.ZERO);
        when(creditInfoRepository.findLatestByCompanyName(null)).thenReturn(List.of(creditInfo));
        when(gradeRepository.findByCompanyIdInOrderByCalculatedAtDescIdDesc(List.of(7L))).thenReturn(List.of());

        CreditInfoResponse response = service.getCreditInfos(null, null, null).get(0);

        assertTrue(response.hasBankruptcy());
        assertFalse(response.hasDelinquency());
        assertNull(response.debtRatio());
        assertNull(response.gradeStatus());
        assertNull(response.defaultProbability());
    }

    @Test
    void filtersByGradeStatusAndFlag() {
        Company stable = company(1L, "에이스정밀");
        Company excluded = company(2L, "동진산업");
        when(creditInfoRepository.findLatestByCompanyName("산업")).thenReturn(List.of(
                creditInfo(10L, stable, false, true, false, false, null, null),
                creditInfo(20L, excluded, false, true, false, false, null, null)));
        when(gradeRepository.findByCompanyIdInOrderByCalculatedAtDescIdDesc(List.of(1L, 2L))).thenReturn(List.of(
                grade(stable, GradeStatus.STABLE, "0.021000", LocalDateTime.of(2026, 11, 1, 9, 0)),
                grade(excluded, GradeStatus.EXCLUDED, "0.094000", LocalDateTime.of(2026, 11, 1, 9, 0))));

        List<CreditInfoResponse> result = service.getCreditInfos("  산업 ", "excluded", "TAX_ARREARS");

        assertEquals(1, result.size());
        assertEquals(20L, result.get(0).creditInfoId());
    }

    @Test
    void closedFlagReturnsNothingUntilColumnExists() {
        Company company = company(1L, "에이스정밀");
        when(creditInfoRepository.findLatestByCompanyName(null)).thenReturn(List.of(
                creditInfo(10L, company, true, true, true, true, null, null)));
        when(gradeRepository.findByCompanyIdInOrderByCalculatedAtDescIdDesc(List.of(1L))).thenReturn(List.of());

        assertTrue(service.getCreditInfos(null, null, "CLOSED").isEmpty());
    }

    @Test
    void emptyCreditInfoSkipsGradeQuery() {
        when(creditInfoRepository.findLatestByCompanyName(null)).thenReturn(List.of());

        assertTrue(service.getCreditInfos("", " ", "").isEmpty());
        verify(gradeRepository, never()).findByCompanyIdInOrderByCalculatedAtDescIdDesc(anyList());
    }

    @Test
    void invalidGradeStatusThrowsBadRequest() {
        GeneralException exception = assertThrows(GeneralException.class,
                () -> service.getCreditInfos(null, "GOOD", null));

        assertEquals(CreditInfoErrorCode.INVALID_GRADE_STATUS, exception.getErrorCode());
        verify(creditInfoRepository, never()).findLatestByCompanyName(any());
    }

    @Test
    void invalidFlagThrowsBadRequest() {
        GeneralException exception = assertThrows(GeneralException.class,
                () -> service.getCreditInfos(null, null, "OVERDUE"));

        assertEquals(CreditInfoErrorCode.INVALID_CREDIT_INFO_FLAG, exception.getErrorCode());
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
