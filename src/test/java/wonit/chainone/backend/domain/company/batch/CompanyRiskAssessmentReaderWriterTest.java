package wonit.chainone.backend.domain.company.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import jakarta.persistence.EntityManager;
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
    void readerReadsOnlyApprovedCompaniesAcrossPagesInIdOrder() {
        Company first = company("100", CompanyStatus.APPROVED);
        company("200", CompanyStatus.PENDING);
        Company second = company("300", CompanyStatus.APPROVED);
        company("400", CompanyStatus.REJECTED);
        Company third = company("500", CompanyStatus.APPROVED);
        entityManager.flush();

        // 페이지 크기를 2로 줄여 페이지가 넘어가는 경우까지 확인합니다.
        CompanyIdItemReader reader = new CompanyIdItemReader(companyRepository, CompanyStatus.APPROVED, 2);
        List<Long> ids = new ArrayList<>();
        for (Long id = reader.read(); id != null; id = reader.read()) {
            ids.add(id);
        }

        assertEquals(List.of(first.getId(), second.getId(), third.getId()), ids);
        assertNull(reader.read());
    }

    @Test
    void writerUpdatesAlertCodeAndIgnoresMissingCompany() {
        Company company = company("100", CompanyStatus.APPROVED);
        entityManager.flush();

        new CompanyAlertCodeWriter(companyRepository).write(Chunk.of(
                new RiskAssessmentResult(company.getId(), 2),
                new RiskAssessmentResult(999_999L, 3)));
        entityManager.flush();
        entityManager.clear();

        assertEquals("2", companyRepository.findById(company.getId()).orElseThrow().getAlertCode());
    }

    private Company company(String number, CompanyStatus status) {
        Company company = Company.builder().businessNumber(number).loginId("login" + number)
                .password("pw").companyName("기업" + number).status(status).alertCode("0").build();
        entityManager.persist(company);
        return company;
    }
}
