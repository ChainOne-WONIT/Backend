package wonit.chainone.backend.domain.operations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import wonit.chainone.backend.domain.company.controller.EmployeeCompanyAccountController;
import wonit.chainone.backend.domain.company.controller.EmployeeCompanySignupController;
import wonit.chainone.backend.domain.company.repository.EmployeeCompanyOperationsRepository;
import wonit.chainone.backend.domain.company.service.EmployeeCompanyAccountService;
import wonit.chainone.backend.domain.company.service.EmployeeCompanySignupService;
import wonit.chainone.backend.domain.employee.service.EmployeeOperationsAccess;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest({EmployeeCompanySignupController.class, EmployeeCompanyAccountController.class,
        EmployeeOperationsController.class})
@ContextConfiguration(classes = EmployeeOperationsIntegrationTest.TestApplication.class)
@Import({EmployeeCompanySignupController.class, EmployeeCompanyAccountController.class, EmployeeOperationsController.class,
        EmployeeCompanySignupService.class, EmployeeCompanyAccountService.class, EmployeeCompanyOperationsRepository.class,
        EmployeeOperationsService.class, EmployeeOperationsAccess.class, SecurityConfig.class, GlobalExceptionHandler.class,
        EmployeeOperationsIntegrationTest.ErdDatabase.class})
@TestPropertySource(properties = "auth.jwt.secret=signup-test-secret-at-least-32-bytes")
class EmployeeOperationsIntegrationTest {
    private static final String SIGNUPS = "/api/v1/employees/companies/signups";
    private static final String ACCOUNTS = "/api/v1/employees/companies/locks";
    private static final String LOGS = "/api/v1/employees/logs";
    private static final String MY_LOGS = "/api/v1/employees/logs/me";

    @Autowired MockMvc mvc;
    @Autowired RequestMappingHandlerMapping requestMappingHandlerMapping;
    @Autowired JwtEncoder jwtEncoder;
    @Autowired JdbcClient jdbcClient;

    @BeforeEach
    void insertErdRows() {
        jdbcClient.sql("delete from log").update();
        jdbcClient.sql("delete from company_term").update();
        jdbcClient.sql("delete from term").update();
        jdbcClient.sql("delete from company").update();
        jdbcClient.sql("delete from employee").update();
        jdbcClient.sql("insert into employee values (1, '운영자', 'ADMIN'), (2, '심사자', 'REVIEWER')").update();
        jdbcClient.sql("""
                insert into company
                  (id, business_number, login_id, company_name, ceo_name, industry, created_at,
                   status, login_fail_count, locked, address)
                values
                  (12, '1234567890', 'alpha_company', 'Alpha% 계정', '대표', '제조', '2026-11-25 10:00:00',
                   'APPROVED', 5, true, '서울'),
                  (19, '9876543210', 'alpha_pending', 'Alpha 일반', '대표', '제조', '2026-11-26 10:00:00',
                   'PENDING', null, null, '안산')
                """).update();
        jdbcClient.sql("""
                insert into term values
                  (30, '금융 약관', true, null, 'FINANCIAL_INFO'), (31, '이전 약관', false, null, 'CREDIT_INFO')
                """).update();
        jdbcClient.sql("insert into company_term values (1, 12, 30, true), (2, 12, 31, false)").update();
        jdbcClient.sql("""
                insert into log
                  (id, created_at, action_type, outcome, reason, target_id, company_id, employee_id)
                values
                  (55, '2026-11-27 10:00:00', 'APPROVE', 'SUCCESS', null, 12, 12, 1),
                  (56, '2026-11-28 10:00:00', 'VIEW_EVALUATION', 'SUCCESS', '승인 심사', 131, 12, 2)
                """).update();
    }

    @Test
    void listsSignupFieldsWithConsentsButIgnoresNonSignupLogs() throws Exception {
        mvc.perform(get(SIGNUPS).param("status", " PENDING,APPROVED ").param("companyName", " alpha% ")
                        .header("Authorization", admin()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("COMMON2000"))
                .andExpect(jsonPath("$.result.length()").value(1))
                .andExpect(jsonPath("$.result[0].companyId").value(12))
                .andExpect(jsonPath("$.result[0].businessNo").value("1234567890"))
                .andExpect(jsonPath("$.result[0].status").value("APPROVED"))
                .andExpect(jsonPath("$.result[0].optionalConsents.financialInfo").value(true))
                .andExpect(jsonPath("$.result[0].optionalConsents.creditInfo").value(false))
                .andExpect(jsonPath("$.result[0].decidedAt").value((Object) null))
                .andExpect(jsonPath("$.result[0].decidedBy").value((Object) null))
                .andExpect(jsonPath("$.result[0].rejectReason").value((Object) null))
                .andExpect(jsonPath("$.result[0].password").doesNotHaveJsonPath());
        mvc.perform(get(SIGNUPS).header("Authorization", admin()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result[0].companyId").value(19));
    }

    @Test
    void readsSignupDetailAndConsentsWithoutWritingAnAuditLog() throws Exception {
        mvc.perform(get("/api/v1/employees/companies/12/signup").param("reason", "가입 심사")
                        .header("Authorization", admin()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.companyId").value(12))
                .andExpect(jsonPath("$.result.address").value("서울"))
                .andExpect(jsonPath("$.result.postalCode").value((Object) null))
                .andExpect(jsonPath("$.result.addressDetail").value((Object) null))
                .andExpect(jsonPath("$.result.contactEmail").value((Object) null))
                .andExpect(jsonPath("$.result.notifications").value((Object) null))
                .andExpect(jsonPath("$.result.terms[0].termId").value(30))
                .andExpect(jsonPath("$.result.terms[0].agreed").value(true))
                .andExpect(jsonPath("$.result.terms[0].required").value((Object) null))
                .andExpect(jsonPath("$.result.terms[1].agreed").value(false))
                .andExpect(jsonPath("$.result.checks[2].ok").value((Object) null));
        mvc.perform(get("/api/v1/employees/companies/12/signup").header("Authorization", admin()))
                .andExpect(status().isBadRequest());
        assertThat(jdbcClient.sql("select count(*) from log").query(Integer.class).single()).isEqualTo(2);
    }

    @Test
    void approvesOnlyPendingCompaniesAndRecordsTheDecision() throws Exception {
        mvc.perform(post("/api/v1/employees/companies/19/approve").header("Authorization", admin()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.status").value("APPROVED"))
                .andExpect(jsonPath("$.result.decidedAt").isNotEmpty())
                .andExpect(jsonPath("$.result.decidedBy").value("운영자"));
        mvc.perform(post("/api/v1/employees/companies/19/reject").header("Authorization", admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"중복 신청\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SIGNUP_STATUS_CONFLICT"));
        mvc.perform(post("/api/v1/employees/companies/99/approve").header("Authorization", admin()))
                .andExpect(status().isNotFound());
        assertThat(jdbcClient.sql("select status from company where id = 19").query(String.class).single())
                .isEqualTo("APPROVED");
        assertThat(jdbcClient.sql("""
                select action_type || ':' || target_id || ':' || company_id || ':' || employee_id
                from log where id not in (55, 56)
                """).query(String.class).list()).containsExactly("SIGNUP_APPROVE:19:19:1");
        mvc.perform(get(SIGNUPS).param("companyName", "Alpha 일반").header("Authorization", admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[0].decidedAt").isNotEmpty())
                .andExpect(jsonPath("$.result[0].decidedBy").value("운영자"))
                .andExpect(jsonPath("$.result[0].rejectReason").value((Object) null));
        mvc.perform(get(LOGS).param("actionType", "SIGNUP_APPROVE").header("Authorization", admin()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.length()").value(1))
                .andExpect(jsonPath("$.result[0].content").value("가입 승인"))
                .andExpect(jsonPath("$.result[0].target").value("19 Alpha 일반"));
    }

    @Test
    void concurrentDecisionsUpdateThePendingCompanyOnlyOnce() throws Exception {
        String token = admin();
        var start = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var approval = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return mvc.perform(post("/api/v1/employees/companies/19/approve").header("Authorization", token))
                        .andReturn().getResponse().getStatus();
            });
            var rejection = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return mvc.perform(post("/api/v1/employees/companies/19/reject").header("Authorization", token)
                                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"등록 정보 불일치\"}"))
                        .andReturn().getResponse().getStatus();
            });
            assertThat(List.of(approval.get(10, TimeUnit.SECONDS), rejection.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 409);
        }
        assertThat(jdbcClient.sql("select status from company where id = 19").query(String.class).single())
                .isIn("APPROVED", "REJECTED");
        assertThat(jdbcClient.sql("select count(*) from log").query(Integer.class).single()).isEqualTo(3);
    }

    @Test
    void validatesAndStoresRejectionReason() throws Exception {
        String path = "/api/v1/employees/companies/19/reject";
        mvc.perform(post(path).header("Authorization", admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(path).header("Authorization", admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"등록 정보 불일치\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.status").value("REJECTED"))
                .andExpect(jsonPath("$.result.decidedAt").isNotEmpty())
                .andExpect(jsonPath("$.result.decidedBy").value("운영자"))
                .andExpect(jsonPath("$.result.rejectReason").value("등록 정보 불일치"));
        assertThat(jdbcClient.sql("select status from company where id = 19").query(String.class).single())
                .isEqualTo("REJECTED");
        assertThat(jdbcClient.sql("select count(*) from log").query(Integer.class).single()).isEqualTo(3);
        mvc.perform(get(SIGNUPS).param("status", "REJECTED").header("Authorization", admin()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.length()").value(1))
                .andExpect(jsonPath("$.result[0].companyId").value(19))
                .andExpect(jsonPath("$.result[0].decidedBy").value("운영자"))
                .andExpect(jsonPath("$.result[0].rejectReason").value("등록 정보 불일치"));
    }

    @Test
    void findsCompanyAccountsUsingErdBusinessNumberAndLockFields() throws Exception {
        for (String query : List.of("alpha%", "ALPHA_COMPANY", "123-45-67890")) {
            mvc.perform(get(ACCOUNTS).param("query", query).param("locked", "true")
                            .header("Authorization", admin()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.result.length()").value(1))
                    .andExpect(jsonPath("$.result[0].companyId").value(12))
                    .andExpect(jsonPath("$.result[0].loginFailCount").value(5))
                    .andExpect(jsonPath("$.result[0].locked").value(true))
                    .andExpect(jsonPath("$.result[0].password").doesNotHaveJsonPath());
        }
        mvc.perform(get(ACCOUNTS).param("query", "alpha_pending").header("Authorization", admin()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result[0].locked").value(false))
                .andExpect(jsonPath("$.result[0].loginFailCount").value(0));
    }

    @Test
    void returnsExistingLogIdsAndFiltersUsingErdForeignKeys() throws Exception {
        mvc.perform(get(LOGS).header("Authorization", admin()).param("employeeName", "심사")
                        .param("target", "Alpha%").param("actionType", "VIEW_EVALUATION")
                        .param("from", "2026-11-28").param("to", "2026-11-28").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.length()").value(1))
                .andExpect(jsonPath("$.result[0].logId").value(56))
                .andExpect(jsonPath("$.result[0].employeeRole").value("REVIEWER"))
                .andExpect(jsonPath("$.result[0].content").value("조회"))
                .andExpect(jsonPath("$.result[0].target").value("131 Alpha% 계정"))
                .andExpect(jsonPath("$.result[0].reason").value("승인 심사"));
        mvc.perform(get(LOGS).header("Authorization", admin()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.length()").value(2))
                .andExpect(jsonPath("$.result[0].logId").value(56))
                .andExpect(jsonPath("$.result[1].logId").value(55));
    }

    @Test
    void limitsOperationsLogResultsAndFiltersToTheThreeErdActions() throws Exception {
        jdbcClient.sql("""
                insert into log (id, created_at, action_type, outcome, target_id, company_id, employee_id)
                values
                  (57, '2026-11-29 10:00:00', 'REJECT', 'SUCCESS', 12, 12, 1),
                  (58, '2026-11-30 10:00:00', 'NOTICE', 'SUCCESS', 12, 12, 1),
                  (59, '2026-11-30 10:00:00', 'READ_MESSAGE', 'SUCCESS', 12, 12, 1),
                  (60, '2026-11-30 10:00:00', 'UPDATE_CREDIT_INFO', 'SUCCESS', 12, 12, 1)
                """).update();

        mvc.perform(get(LOGS).param("size", "3").header("Authorization", admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.length()").value(3))
                .andExpect(jsonPath("$.result[0].actionType").value("REJECT"))
                .andExpect(jsonPath("$.result[0].content").value("반려"))
                .andExpect(jsonPath("$.result[1].actionType").value("VIEW_EVALUATION"))
                .andExpect(jsonPath("$.result[2].actionType").value("APPROVE"));
        for (String action : List.of("NOTICE", "READ_MESSAGE", "UPDATE_CREDIT_INFO")) {
            mvc.perform(get(LOGS).param("actionType", action).header("Authorization", admin()))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void myLogsShowOnlyMyOperationsLogsForAnyEmployeeRole() throws Exception {
        jdbcClient.sql("""
                insert into log (id, created_at, action_type, outcome, reason, target_id, company_id, employee_id)
                values
                  (61, '2026-11-29 09:00:00', 'REJECT', 'SUCCESS', '서류 미비', 131, 12, 2),
                  (62, '2026-11-29 10:00:00', 'READ_MESSAGE', 'SUCCESS', 'overdue-3', 3, null, 2),
                  (63, '2026-11-29 11:00:00', 'SIGNUP_APPROVE', 'SUCCESS', null, 19, 19, 1)
                """).update();
        String reviewer = bearer("EMPLOYEE:2", "EMPLOYEE", "REVIEWER", 300);

        // 심사자: 본인 기록 중 운영 처리·조회 기록에 나오는 종류만 (알림 읽음 제외), 최근 순
        mvc.perform(get(MY_LOGS).header("Authorization", reviewer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.length()").value(2))
                .andExpect(jsonPath("$.result[0].logId").value(61))
                .andExpect(jsonPath("$.result[0].content").value("반려"))
                .andExpect(jsonPath("$.result[0].reason").value("서류 미비"))
                .andExpect(jsonPath("$.result[0].target").value("131 Alpha% 계정"))
                .andExpect(jsonPath("$.result[1].logId").value(56));
        mvc.perform(get(MY_LOGS).param("since", "2026-11-29T00:00:00").header("Authorization", reviewer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.length()").value(1))
                .andExpect(jsonPath("$.result[0].logId").value(61));
        // 운영자: 본인 기록만
        mvc.perform(get(MY_LOGS).param("size", "1").header("Authorization", admin()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.length()").value(1))
                .andExpect(jsonPath("$.result[0].logId").value(63))
                .andExpect(jsonPath("$.result[0].content").value("가입 승인"));
        // 토큰 역할이 DB와 다르거나 기업 계정·토큰 없음이면 거절
        mvc.perform(get(MY_LOGS).header("Authorization", bearer("EMPLOYEE:2", "EMPLOYEE", "ADMIN", 300)))
                .andExpect(status().isForbidden());
        mvc.perform(get(MY_LOGS).header("Authorization", bearer("COMPANY:12", "COMPANY", "COMPANY", 300)))
                .andExpect(status().isForbidden());
        mvc.perform(get(MY_LOGS)).andExpect(status().isUnauthorized());
        mvc.perform(get(MY_LOGS).param("size", "0").header("Authorization", reviewer))
                .andExpect(status().isBadRequest());
    }

    @Test
    void classifiesAuthenticationAndChecksEmployeeRoleForAllReads() throws Exception {
        for (String path : List.of(SIGNUPS, ACCOUNTS, LOGS)) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("TOKEN_NOT_EXIST"));
            mvc.perform(get(path).header("Authorization", "Bearer invalid"))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
            mvc.perform(get(path).header("Authorization", bearer("EMPLOYEE:1", "EMPLOYEE", "ADMIN", -300)))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
            mvc.perform(get(path).header("Authorization", bearer("EMPLOYEE:2", "EMPLOYEE", "REVIEWER", 300)))
                    .andExpect(status().isForbidden());
            mvc.perform(get(path).header("Authorization", bearer("EMPLOYEE:2", "EMPLOYEE", "ADMIN", 300)))
                    .andExpect(status().isForbidden());
            mvc.perform(get(path).header("Authorization", bearer("COMPANY:12", "COMPANY", "COMPANY", 300)))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void rejectsInvalidFilters() throws Exception {
        mvc.perform(get(SIGNUPS).param("status", "PENDING,").header("Authorization", admin()))
                .andExpect(status().isBadRequest());
        mvc.perform(get(ACCOUNTS).param("locked", "invalid").header("Authorization", admin()))
                .andExpect(status().isBadRequest());
        mvc.perform(get(LOGS).param("size", "0").header("Authorization", admin()))
                .andExpect(status().isBadRequest());
        mvc.perform(get(LOGS).param("actionType", "UNKNOWN").header("Authorization", admin()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void registersExactlyTheOperationsEndpoints() {
        var controllers = Set.of(EmployeeCompanySignupController.class, EmployeeCompanyAccountController.class,
                EmployeeOperationsController.class);
        var operations = requestMappingHandlerMapping.getHandlerMethods().entrySet().stream()
                .filter(entry -> controllers.contains(entry.getValue().getBeanType()))
                .flatMap(entry -> entry.getKey().getPatternValues().stream()
                        .flatMap(path -> entry.getKey().getMethodsCondition().getMethods().stream()
                                .map(method -> method.name() + " " + path)))
                .toList();
        assertThat(operations).containsExactlyInAnyOrder(
                "GET " + SIGNUPS,
                "GET /api/v1/employees/companies/{companyId}/signup",
                "POST /api/v1/employees/companies/{companyId}/approve",
                "POST /api/v1/employees/companies/{companyId}/reject",
                "GET " + ACCOUNTS,
                "GET " + LOGS,
                "GET " + MY_LOGS);
    }

    private String admin() {
        return bearer("EMPLOYEE:1", "EMPLOYEE", "ADMIN", 300);
    }

    private String bearer(String subject, String type, String role, long secondsToExpiry) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().subject(subject).claim("accountType", type)
                .claim("role", role).issuedAt(now.minusSeconds(600)).expiresAt(now.plusSeconds(secondsToExpiry)).build();
        return "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableTransactionManagement
    static class ErdDatabase {
        @Bean
        DataSource erdDataSource() {
            var dataSource = new DriverManagerDataSource("jdbc:h2:mem:issue33_erd;MODE=MySQL;DB_CLOSE_DELAY=-1");
            var jdbc = new JdbcTemplate(dataSource);
            jdbc.execute("""
                    create table company (
                        id bigint primary key, business_number varchar(20), login_id varchar(60),
                        company_name varchar(100), ceo_name varchar(60), industry varchar(60), created_at timestamp,
                        status varchar(20), login_fail_count integer, locked boolean, address varchar(255)
                    )
                    """);
            jdbc.execute("create table employee (id bigint primary key, name varchar(60), role varchar(20))");
            jdbc.execute("""
                    create table log (
                        id bigint auto_increment primary key, created_at timestamp, updated_at timestamp,
                        action_type varchar(30),
                        outcome varchar(30), reason varchar(255), target_id bigint, request_id varchar(80),
                        company_id bigint references company(id), employee_id bigint references employee(id)
                    )
                    """);
            jdbc.execute("""
                    create table term (
                        id bigint primary key, term_title varchar(100), is_active boolean, is_required boolean,
                        term_type varchar(30)
                    )
                    """);
            jdbc.execute("""
                    create table company_term (
                        id bigint primary key, company_id bigint references company(id),
                        term_id bigint references term(id), is_agreed boolean
                    )
                    """);
            return dataSource;
        }

        @Bean
        JdbcClient jdbcClient(DataSource dataSource) {
            return JdbcClient.create(dataSource);
        }

        @Bean
        JdbcTransactionManager transactionManager(DataSource dataSource) {
            return new JdbcTransactionManager(dataSource);
        }
    }
}
