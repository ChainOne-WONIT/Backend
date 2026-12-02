package wonit.chainone.backend.domain.credit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;
import wonit.chainone.backend.domain.credit.dto.response.CompanyGradeResponse;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.GradeTriggerType;
import wonit.chainone.backend.domain.credit.exception.CompanyCreditErrorCode;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class CompanyGradeServiceTest {
    @Mock GradeRepository grades;

    CompanyGradeService service;

    @BeforeEach
    void setUp() {
        service = new CompanyGradeService(grades, JsonMapper.builder().build());
    }

    @Test
    void myGradeMapsFactorsToReasons() {
        Grade grade = grade(new BigDecimal("0.012"), """
                [{"type":"NEGATIVE","message":"부채비율이 상승했습니다. (205% → 230%)"},
                 {"type":"POSITIVE","message":"업력 28년, 연체 없이 거래를 이어 오고 있습니다."}]
                """);
        when(grades.findFirstByCompanyIdOrderByCalculatedAtDescIdDesc(3L)).thenReturn(Optional.of(grade));

        CompanyGradeResponse result = service.myGrade(3L);

        assertEquals(40L, result.gradeId());
        assertEquals(GradeStatus.STABLE, result.gradeStatus());
        assertEquals(15, result.score());
        assertEquals(GradeTriggerType.MONTHLY, result.triggerType());
        assertEquals(List.of(
                new CompanyGradeResponse.Reason("부채비율이 상승했습니다. (205% → 230%)", "warn"),
                new CompanyGradeResponse.Reason("업력 28년, 연체 없이 거래를 이어 오고 있습니다.", "good")),
                result.reasons());
    }

    @Test
    void plainTextExplanationIsSplitByLine() {
        Grade grade = grade(null, "부채비율이 상승했습니다.\n매출이 줄었습니다.\n");
        when(grades.findFirstByCompanyIdOrderByCalculatedAtDescIdDesc(3L)).thenReturn(Optional.of(grade));

        CompanyGradeResponse result = service.myGrade(3L);

        assertNull(result.score());
        assertEquals(List.of(new CompanyGradeResponse.Reason("부채비율이 상승했습니다.", null),
                new CompanyGradeResponse.Reason("매출이 줄었습니다.", null)), result.reasons());
    }

    @Test
    void scoreFollowsStableAndExcludedThresholds() {
        assertEquals(0, CompanyGradeService.score(BigDecimal.ZERO));
        assertEquals(50, CompanyGradeService.score(new BigDecimal("0.04")));
        assertEquals(75, CompanyGradeService.score(new BigDecimal("0.08")));
        assertEquals(100, CompanyGradeService.score(new BigDecimal("0.5")));
    }

    @Test
    void missingGradeIsNotFound() {
        when(grades.findFirstByCompanyIdOrderByCalculatedAtDescIdDesc(3L)).thenReturn(Optional.empty());

        GeneralException error = assertThrows(GeneralException.class, () -> service.myGrade(3L));
        assertEquals(CompanyCreditErrorCode.CREDIT_RISK_NOT_EVALUATED, error.getErrorCode());
    }

    private Grade grade(BigDecimal probability, String explanation) {
        Grade grade = Grade.builder().defaultProbability(probability).gradeStatus(GradeStatus.STABLE)
                .calculatedAt(LocalDateTime.of(2026, 11, 1, 0, 0)).triggerType(GradeTriggerType.MONTHLY)
                .explanation(explanation).build();
        ReflectionTestUtils.setField(grade, "id", 40L);
        return grade;
    }
}
