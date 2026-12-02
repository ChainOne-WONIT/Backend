package wonit.chainone.backend.domain.company.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import wonit.chainone.backend.BackendApplication;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.enums.LogTargetType;
import wonit.chainone.backend.domain.log.repository.LogRepository;

@SpringBootTest(classes = BackendApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:company_accounts;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
        "spring.datasource.password=", "spring.jpa.hibernate.ddl-auto=create-drop",
        "auth.jwt.secret=account-unlock-test-secret-at-least-32-bytes"
})
@AutoConfigureMockMvc
@Transactional
class EmployeeCompanyAccountIntegrationTest {
    private static final String BASE = "/api/v1/employees/companies";
    private static final String OLD_PASSWORD = "OldLocalTestPassword!";
    private static final String REASON = "전화로 대표자 본인 확인";

    @Autowired MockMvc mvc;
    @Autowired CompanyRepository companies;
    @Autowired EmployeeRepository employees;
    @Autowired PasswordEncoder passwords;
    @Autowired JwtEncoder jwtEncoder;
    @Autowired EntityManager entityManager;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoSpyBean LogRepository logs;

    @Test
    void filtersByLockAndLiteralCompanyNameLoginIdAndBusinessNumber() throws Exception {
        Employee admin = employee(EmployeeRole.ADMIN);
        Company locked = company("Locked% Example", "test_locked", "1234567890", CompanyStatus.APPROVED, true, 5);
        company("Other Example", "test_unlocked", "1234567891", CompanyStatus.PENDING, null, null);
        String token = bearer(admin.getId(), "EMPLOYEE", "ADMIN", 600);
        for (String query : new String[]{"locked%", "TEST_LOCKED", "123-45-67890"}) {
            mvc.perform(get(BASE + "/locks").param("query", query).param("locked", "true")
                            .header("Authorization", token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.result.length()").value(1))
                    .andExpect(jsonPath("$.result[0].companyId").value(locked.getId()))
                    .andExpect(jsonPath("$.result[0].businessNo").value("1234567890"))
                    .andExpect(jsonPath("$.result[0].loginFailCount").value(5))
                    .andExpect(jsonPath("$.result[0].locked").value(true))
                    .andExpect(jsonPath("$.result[0].password").doesNotHaveJsonPath());
        }
        mvc.perform(get(BASE + "/locks").param("locked", "false").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.length()").value(2));
        mvc.perform(get(BASE + "/locks").param("query", "test_unlocked").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result[0].locked").value(false))
                .andExpect(jsonPath("$.result[0].loginFailCount").value(0));
        mvc.perform(get(BASE + "/locks").param("locked", "not-a-boolean").header("Authorization", token))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON4000"));
    }

    @Test
    void unlockReplacesThePasswordAndMakesTheAccountUsableWithoutLeakingTheSecretInListOrAudit() throws Exception {
        Employee admin = employee(EmployeeRole.ADMIN);
        Company locked = company("Locked Example", "test_locked", "1234567890", CompanyStatus.APPROVED, true, 5);
        var login = "/api/v1/auth/companies/login";
        mvc.perform(post(login).contentType(MediaType.APPLICATION_JSON).content(loginBody(locked, OLD_PASSWORD)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCOUNT_UNAVAILABLE"));

        String response = mvc.perform(unlock(locked.getId(), REASON)
                        .header("Authorization", bearer(admin.getId(), "EMPLOYEE", "ADMIN", 600)))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("COMMON2000"))
                .andExpect(jsonPath("$.result.companyId").value(locked.getId()))
                .andExpect(jsonPath("$.result.locked").value(false))
                .andExpect(jsonPath("$.result.loginFailCount").value(0))
                .andReturn().getResponse().getContentAsString();
        String temporaryPassword = JsonPath.read(response, "$.result.temporaryPassword");
        assertThat(temporaryPassword).matches("Tmp-[A-Za-z0-9_-]{24}");

        entityManager.clear();
        Company saved = companies.findById(locked.getId()).orElseThrow();
        assertThat(saved.getPassword()).isNotEqualTo(temporaryPassword);
        assertThat(passwords.matches(temporaryPassword, saved.getPassword())).isTrue();
        assertThat(saved.getLocked()).isFalse();
        assertThat(saved.getLoginFailCount()).isZero();
        assertThat(logs.findAll()).singleElement().satisfies(log -> {
            assertThat(log.getActionType()).isEqualTo(LogActionType.UNLOCK);
            assertThat(log.getTargetType()).isEqualTo(LogTargetType.COMPANY_ACCOUNT);
            assertThat(log.getCompany().getId()).isEqualTo(locked.getId());
            assertThat(log.getTargetId()).isEqualTo(locked.getId());
            assertThat(log.getEmployee().getId()).isEqualTo(admin.getId());
            assertThat(log.getOutcome()).isEqualTo(LogOutcome.SUCCESS);
            assertThat(log.getReason()).isEqualTo(REASON);
        });
        mvc.perform(post(login).contentType(MediaType.APPLICATION_JSON).content(loginBody(locked, OLD_PASSWORD)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
        mvc.perform(post(login).contentType(MediaType.APPLICATION_JSON).content(loginBody(locked, temporaryPassword)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.accessToken").isString());
        mvc.perform(get(BASE + "/locks").param("query", locked.getLoginId())
                        .header("Authorization", bearer(admin.getId(), "EMPLOYEE", "ADMIN", 600)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result[0].temporaryPassword").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.result[0].password").doesNotHaveJsonPath());
    }

    @ParameterizedTest
    @EnumSource(value = CompanyStatus.class, names = {"PENDING", "REJECTED"})
    void doesNotUnlockUnapprovedCompanies(CompanyStatus companyStatus) throws Exception {
        Employee admin = employee(EmployeeRole.ADMIN);
        Company company = company("Other Example", "test_unapproved", "1234567891", companyStatus, true, 5);
        mvc.perform(unlock(company.getId(), REASON).header("Authorization", bearer(admin.getId(), "EMPLOYEE", "ADMIN", 600)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("COMPANY_NOT_APPROVED"));
        assertThat(company.getLocked()).isTrue();
        assertThat(logs.count()).isZero();
    }

    @Test
    void rejectsBlankReasonAndUnknownCompany() throws Exception {
        Employee admin = employee(EmployeeRole.ADMIN);
        String token = bearer(admin.getId(), "EMPLOYEE", "ADMIN", 600);
        mvc.perform(unlock(999999L, " ").header("Authorization", token))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON4000"));
        mvc.perform(unlock(999999L, REASON).header("Authorization", token))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("USER_4041"));
        assertThat(logs.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void routesClassifyAuthenticationFailuresAndBlockNonAdmins(boolean unlock) throws Exception {
        Employee reviewer = employee(EmployeeRole.REVIEWER);
        mvc.perform(request(unlock)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_NOT_EXIST"));
        mvc.perform(request(unlock).header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
        mvc.perform(request(unlock).header("Authorization", bearer(reviewer.getId(), "EMPLOYEE", "REVIEWER", -300)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
        mvc.perform(request(unlock).header("Authorization", bearer(reviewer.getId(), "EMPLOYEE", "REVIEWER", 600)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mvc.perform(request(unlock).header("Authorization", bearer(1L, "COMPANY", "COMPANY", 600)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void auditFailureRollsBackThePasswordAndUnlock() throws Exception {
        var transaction = new TransactionTemplate(transactionManager);
        Employee admin = transaction.execute(status -> employee(EmployeeRole.ADMIN));
        Company before = transaction.execute(status -> company(
                "Rollback Example", "test_rollback", "1234567892", CompanyStatus.APPROVED, true, 5));
        try {
            doAnswer(invocation -> {
                entityManager.persist(invocation.getArgument(0, Log.class));
                entityManager.flush();
                throw new IllegalStateException("simulated audit failure");
            }).when(logs).saveAndFlush(any(Log.class));
            mvc.perform(unlock(before.getId(), REASON)
                            .header("Authorization", bearer(admin.getId(), "EMPLOYEE", "ADMIN", 600)))
                    .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("SERVER_5001"))
                    .andExpect(jsonPath("$.result.temporaryPassword").doesNotHaveJsonPath());

            transaction.executeWithoutResult(status -> {
                Company after = companies.findById(before.getId()).orElseThrow();
                assertThat(after.getPassword()).isEqualTo(before.getPassword());
                assertThat(after.getLocked()).isTrue();
                assertThat(after.getLoginFailCount()).isEqualTo(5);
                assertThat(logs.count()).isZero();
            });
        } finally {
            transaction.executeWithoutResult(status -> {
                companies.deleteById(before.getId());
                employees.deleteById(admin.getId());
            });
        }
    }

    private Employee employee(EmployeeRole role) {
        return employees.saveAndFlush(Employee.builder().employeeNumber("OPS-" + UUID.randomUUID())
                .name("운영 테스트 직원").role(role).build());
    }

    private Company company(String name, String loginId, String registration, CompanyStatus status,
                            Boolean locked, Integer failures) {
        return companies.saveAndFlush(Company.builder().companyName(name).loginId(loginId)
                .businessNumber(registration).password(passwords.encode(OLD_PASSWORD)).status(status)
                .locked(locked).loginFailCount(failures).build());
    }

    private MockHttpServletRequestBuilder request(boolean unlock) {
        return unlock ? unlock(1L, REASON) : get(BASE + "/locks");
    }

    private MockHttpServletRequestBuilder unlock(long companyId, String reason) {
        return post(BASE + "/{companyId}/unlock", companyId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"" + reason + "\"}");
    }

    private String loginBody(Company company, String password) {
        return "{\"loginId\":\"%s\",\"password\":\"%s\"}".formatted(company.getLoginId(), password);
    }

    private String bearer(Long id, String type, String role, long secondsToExpiry) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().subject(type + ":" + id).claim("accountType", type)
                .claim("role", role).issuedAt(now.minusSeconds(600)).expiresAt(now.plusSeconds(secondsToExpiry)).build();
        return "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
