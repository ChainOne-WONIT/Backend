package wonit.chainone.backend.domain.company.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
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
    void writerSavesStageCodeAndIgnoresMissingCompany() {
        Company company = company("100", CompanyStatus.APPROVED, "005930");
        entityManager.flush();

        new CompanyAlertCodeWriter(companyRepository).write(Chunk.of(
                RiskAssessmentResult.of(company.getId(), new BigDecimal("55.10")),
                RiskAssessmentResult.of(999_999L, new BigDecimal("70"))));
        entityManager.flush();
        entityManager.clear();

        assertEquals("2", companyRepository.findById(company.getId()).orElseThrow().getAlertCode());
    }

    private Company company(String number, CompanyStatus status, String stockCode) {
        Company company = Company.builder().businessNumber(number).loginId("login" + number)
                .password("pw").companyName("기업" + number).status(status).stockCode(stockCode)
                .alertCode("0").build();
        entityManager.persist(company);
        return company;
    }
}
