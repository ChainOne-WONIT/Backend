package wonit.chainone.backend.domain.company.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;

@DataJpaTest
@TestPropertySource(properties = {
        "DB_URL=jdbc:h2:mem:company-risk;MODE=MySQL",
        "DB_USERNAME=sa",
        "DB_PASSWORD=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class CompanyRiskAssessmentReaderWriterTest {
    @Autowired CompanyRepository companyRepository;
    @Autowired AlertRepository alertRepository;
    @Autowired EntityManager entityManager;

    @Test
    void readerReadsApprovedCompaniesWithStockCodeAcrossPagesInIdOrder() {
        Company first = company("100", CompanyStatus.APPROVED, "005930");
        company("200", CompanyStatus.PENDING, "000660");
        Company second = company("300", CompanyStatus.APPROVED, "035720");
        company("400", CompanyStatus.APPROVED, null);
        company("500", CompanyStatus.APPROVED, "");
        Company third = company("600", CompanyStatus.APPROVED, "000270");
        entityManager.flush();

        // 페이지 크기를 2로 줄여 페이지가 넘어가는 경우까지 확인합니다.
        CompanyIdItemReader reader = new CompanyIdItemReader(companyRepository, CompanyStatus.APPROVED, 2);
        List<RiskAssessmentTarget> targets = new ArrayList<>();
        for (RiskAssessmentTarget target = reader.read(); target != null; target = reader.read()) {
            targets.add(target);
        }

        assertEquals(List.of(
                new RiskAssessmentTarget(first.getId(), "005930"),
                new RiskAssessmentTarget(second.getId(), "035720"),
                new RiskAssessmentTarget(third.getId(), "000270")), targets);
        assertNull(reader.read());
    }

    @Test
    void writerSavesScoreAndIgnoresMissingCompany() {
        Company company = company("100", CompanyStatus.APPROVED, "005930");
        entityManager.flush();

        writer().write(Chunk.of(
                RiskAssessmentResult.of(company.getId(), new BigDecimal("35.40")),
                RiskAssessmentResult.of(999_999L, new BigDecimal("70"))));
        entityManager.flush();
        entityManager.clear();

        assertEquals(35, companyRepository.findById(company.getId()).orElseThrow().getAlertCode());
        assertTrue(activeAlerts(company).isEmpty());
    }

    @Test
    void writerCreatesAlertWhenScoreReachesCautionThreshold() {
        Company company = company("100", CompanyStatus.APPROVED, "005930");
        entityManager.flush();

        writer().write(Chunk.of(RiskAssessmentResult.of(company.getId(), new BigDecimal("72.5"))));
        entityManager.flush();
        entityManager.clear();

        List<Alert> active = activeAlerts(company);
        assertEquals(1, active.size());
        assertEquals(0, new BigDecimal("73").compareTo(active.get(0).getTotalScore()));
        assertEquals("AI 위험 평가 73점", active.get(0).getReasons());
    }

    @Test
    void writerUpdatesScoreOfActiveAlertWhileAboveThreshold() {
        Company company = company("100", CompanyStatus.APPROVED, "005930");
        Alert alert = alert(company, "45");
        entityManager.flush();

        writer().write(Chunk.of(RiskAssessmentResult.of(company.getId(), new BigDecimal("60"))));
        entityManager.flush();
        entityManager.clear();

        List<Alert> active = activeAlerts(company);
        assertEquals(1, active.size());
        assertEquals(alert.getId(), active.get(0).getId());
        assertEquals(0, new BigDecimal("60").compareTo(active.get(0).getTotalScore()));
        assertEquals("이벤트: 부도 (2026-12-01)\nAI 위험 평가 60점", active.get(0).getReasons());
    }

    @Test
    void writerEndsActiveAlertsWhenScoreDropsBelowThreshold() {
        Company company = company("100", CompanyStatus.APPROVED, "005930");
        Alert alert = alert(company, "65");
        entityManager.flush();

        writer().write(Chunk.of(RiskAssessmentResult.of(company.getId(), new BigDecimal("20"))));
        entityManager.flush();
        entityManager.clear();

        assertTrue(activeAlerts(company).isEmpty());
        assertNotNull(alertRepository.findById(alert.getId()).orElseThrow().getEndAt());
    }

    private CompanyAlertCodeWriter writer() {
        return new CompanyAlertCodeWriter(companyRepository, alertRepository);
    }

    private Alert alert(Company company, String score) {
        Alert alert = Alert.builder().company(company).totalScore(new BigDecimal(score))
                .reasons("이벤트: 부도 (2026-12-01)").build();
        entityManager.persist(alert);
        return alert;
    }

    private List<Alert> activeAlerts(Company company) {
        return alertRepository.findActiveByCompanyIds(List.of(company.getId()), LocalDateTime.now().plusSeconds(1));
    }

    private Company company(String number, CompanyStatus status, String stockCode) {
        Company company = Company.builder().businessNumber(number).loginId("login" + number)
                .password("pw").companyName("기업" + number).status(status).stockCode(stockCode)
                .build();
        entityManager.persist(company);
        return company;
    }
}
