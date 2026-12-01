package wonit.chainone.backend.domain.credit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static wonit.chainone.backend.domain.credit.CreditInfoFixtures.currentOfMockup;
import static wonit.chainone.backend.domain.credit.CreditInfoFixtures.previousOfMockup;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.company.repository.CreditInfoRepository;
import wonit.chainone.backend.domain.credit.dto.response.CreditRiskFactorResponse;
import wonit.chainone.backend.domain.credit.dto.response.CreditRiskResponse;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.GradeTriggerType;
import wonit.chainone.backend.domain.credit.enums.RiskFactorType;
import wonit.chainone.backend.domain.credit.exception.CreditRiskErrorCode;
import wonit.chainone.backend.domain.credit.model.CreditRiskFactorExtractor;
import wonit.chainone.backend.domain.credit.model.CreditRiskModel;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class CreditRiskServiceTest {
    @Mock GradeRepository gradeRepository;
    @Mock CreditInfoRepository creditInfoRepository;
    @Mock CompanyRepository companyRepository;
    @Mock CreditRiskExplanationGenerator explanationGenerator;
    @Mock Company company;
    CreditRiskService service;

    @BeforeEach
    void setUp() {
        service = new CreditRiskService(gradeRepository, creditInfoRepository, companyRepository,
                new CreditRiskModel(), new CreditRiskFactorExtractor(), explanationGenerator,
                JsonMapper.builder().build());
    }

    @Test
    void evaluateStoresRuleResultWithGeneratedSentences() {
        when(creditInfoRepository.findTop2ByCompanyIdOrderByIdDesc(5L))
                .thenReturn(List.of(currentOfMockup(), previousOfMockup()));
        when(companyRepository.getReferenceById(5L)).thenReturn(company);
        when(explanationGenerator.explain(anyList())).thenReturn(List.of("문장1", "문장2", "문장3"));
        when(gradeRepository.save(any(Grade.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Grade grade = service.evaluate(5L, GradeTriggerType.APPLICATION);

        assertEquals(GradeStatus.STABLE, grade.getGradeStatus());
        assertEquals(GradeTriggerType.APPLICATION, grade.getTriggerType());
        assertEquals(company, grade.getCompany());
        assertEquals("[{\"type\":\"NEGATIVE\",\"message\":\"문장1\"},{\"type\":\"NEGATIVE\",\"message\":\"문장2\"},"
                + "{\"type\":\"POSITIVE\",\"message\":\"문장3\"}]", grade.getExplanation());
        verify(gradeRepository).save(grade);
    }

    @Test
    void evaluateWithoutCreditInfoFails() {
        when(creditInfoRepository.findTop2ByCompanyIdOrderByIdDesc(5L)).thenReturn(List.of());

        GeneralException error = assertThrows(GeneralException.class,
                () -> service.evaluate(5L, GradeTriggerType.MONTHLY));
        assertEquals(CreditRiskErrorCode.CREDIT_INFO_NOT_FOUND, error.getErrorCode());
    }

    @Test
    void getReturnsLatestGradeWithScoreAndFactors() {
        LocalDateTime at = LocalDateTime.of(2026, 11, 30, 9, 0);
        Grade grade = Grade.builder()
                .company(company)
                .defaultProbability(new BigDecimal("0.012000"))
                .gradeStatus(GradeStatus.STABLE)
                .calculatedAt(at)
                .triggerType(GradeTriggerType.MONTHLY)
                .explanation("[{\"type\":\"POSITIVE\",\"message\":\"업력 28년\"}]")
                .build();
        when(gradeRepository.findFirstByCompanyIdOrderByIdDesc(5L)).thenReturn(Optional.of(grade));

        CreditRiskResponse response = service.getCreditRisk(5L);

        assertEquals(new CreditRiskResponse(15, GradeStatus.STABLE, new BigDecimal("0.012000"), at,
                List.of(new CreditRiskFactorResponse(RiskFactorType.POSITIVE, "업력 28년"))), response);
    }

    @Test
    void getToleratesLegacyPlainTextExplanation() {
        Grade grade = Grade.builder()
                .company(company)
                .defaultProbability(new BigDecimal("0.05"))
                .gradeStatus(GradeStatus.WATCH)
                .calculatedAt(LocalDateTime.now())
                .triggerType(GradeTriggerType.ALERT)
                .explanation("예전 평문 설명")
                .build();
        when(gradeRepository.findFirstByCompanyIdOrderByIdDesc(5L)).thenReturn(Optional.of(grade));

        assertEquals(List.of(), service.getCreditRisk(5L).factors());
    }

    @Test
    void getWithoutGradeFails() {
        when(gradeRepository.findFirstByCompanyIdOrderByIdDesc(5L)).thenReturn(Optional.empty());

        GeneralException error = assertThrows(GeneralException.class, () -> service.getCreditRisk(5L));
        assertEquals(CreditRiskErrorCode.CREDIT_RISK_NOT_EVALUATED, error.getErrorCode());
    }
}
