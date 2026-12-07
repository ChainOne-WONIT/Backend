package wonit.chainone.backend.domain.log.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;

@DataJpaTest
@TestPropertySource(properties = {
        "DB_URL=jdbc:h2:mem:log;MODE=MySQL",
        "DB_USERNAME=sa",
        "DB_PASSWORD=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class LogRepositoryTest {
    @Autowired LogRepository logs;
    @Autowired EntityManager entityManager;

    @Test
    void findMyLogsFiltersByEmployeeAndSinceInLatestOrder() {
        Company company = Company.builder().businessNumber("1000000000").loginId("company")
                .password("hash").companyName("동진산업(주)").status(CompanyStatus.APPROVED).build();
        Employee me = Employee.builder().employeeNumber("E1").role(EmployeeRole.REVIEWER).build();
        Employee other = Employee.builder().employeeNumber("E2").role(EmployeeRole.REVIEWER).build();
        entityManager.persist(company);
        entityManager.persist(me);
        entityManager.persist(other);

        Long old = save(me, company, LocalDateTime.of(2026, 11, 10, 9, 0));
        Long middle = save(me, null, LocalDateTime.of(2026, 11, 20, 9, 0));
        Long latest = save(me, company, LocalDateTime.of(2026, 11, 21, 14, 3));
        save(other, company, LocalDateTime.of(2026, 11, 22, 9, 0));
        // 알림 읽음 기록은 내 처리 기록에 나오지 않는다
        Log read = Log.builder().actionType(LogActionType.READ_MESSAGE).outcome(LogOutcome.SUCCESS)
                .reason("overdue-3").targetId(3L).employee(me).build();
        entityManager.persist(read);
        entityManager.flush();
        entityManager.clear();

        List<Log> all = logs.findMyLogs(me.getId(), null, PageRequest.of(0, 20));
        assertEquals(List.of(latest, middle, old), all.stream().map(Log::getId).toList());
        assertEquals("동진산업(주)", all.getFirst().getCompany().getCompanyName());

        List<Log> limited = logs.findMyLogs(me.getId(), null, PageRequest.of(0, 2));
        assertEquals(List.of(latest, middle), limited.stream().map(Log::getId).toList());

        List<Log> since = logs.findMyLogs(me.getId(), LocalDateTime.of(2026, 11, 20, 9, 0),
                PageRequest.of(0, 20));
        assertEquals(List.of(latest, middle), since.stream().map(Log::getId).toList());
    }

    private Long save(Employee employee, Company company, LocalDateTime createdAt) {
        Log log = Log.builder().actionType(LogActionType.VIEW_EVALUATION).outcome(LogOutcome.SUCCESS)
                .reason("LIMIT_REVIEW").targetId(31L).company(company).employee(employee).build();
        entityManager.persist(log);
        entityManager.flush();
        entityManager.createQuery("update Log l set l.createdAt = :createdAt where l.id = :id")
                .setParameter("createdAt", createdAt)
                .setParameter("id", log.getId())
                .executeUpdate();
        return log.getId();
    }
}
