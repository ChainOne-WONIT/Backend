package wonit.chainone.backend.domain.operations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.BackendApplication;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;

@SpringBootTest(classes = BackendApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:ops_settings;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
        "spring.datasource.password=", "spring.jpa.hibernate.ddl-auto=create-drop",
        "auth.jwt.secret=account-unlock-test-secret-at-least-32-bytes"
})
@AutoConfigureMockMvc
@Transactional
class EmployeeOperationsIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired EmployeeRepository employees;
    @Autowired JwtEncoder jwtEncoder;
    @Autowired EntityManager entityManager;

    private static final String SETTINGS = """
            {"grade":{"stableBelow":4,"excludeFrom":8,"perOrderRatio":80},
             "weights":{"payDelay":20,"repayDelay":25,"orderDrop":10,"deliveryDelay":10,"event":30},
             "stages":{"watch":20,"caution":40,"alert":60}}
            """;

    @Test
    void savesRevisionsAndFindsMatchingAuditEntries() throws Exception {
        Employee admin = employee(EmployeeRole.ADMIN);
        String token = bearer(admin.getId(), "EMPLOYEE", "ADMIN", 600);
        for (String payload : new String[]{SETTINGS, SETTINGS.replace("80", "70")}) {
            mvc.perform(put("/api/v1/employees/settings").header("Authorization", token)
                            .contentType(MediaType.APPLICATION_JSON).content(payload))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.result.grade.perOrderRatio")
                            .value(payload.contains("80") ? 80 : 70));
        }
        var values = entityManager.createQuery("select r.settingsJson from OperationsSettingsRevision r order by r.id",
                String.class).getResultList();
        assertThat(values).hasSize(2);
        assertThat(values.get(1)).contains("70");
        mvc.perform(get("/api/v1/employees/logs").header("Authorization", token)
                        .param("employeeName", "운영").param("target", "설정").param("actionType", "SETTINGS_UPDATE")
                        .param("from", "2000-01-01").param("to", "2099-12-31").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.length()").value(1))
                .andExpect(jsonPath("$.result[0].content").value("설정값 저장"));
        mvc.perform(get("/api/v1/employees/logs").header("Authorization", token).param("target", "missing"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.length()").value(0));
    }

    @Test
    void validatesRequestsAndEnforcesAdmin() throws Exception {
        String token = bearer(employee(EmployeeRole.ADMIN).getId(), "EMPLOYEE", "ADMIN", 600);
        mvc.perform(put("/api/v1/employees/settings").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/employees/logs").header("Authorization", token).param("size", "0"))
                .andExpect(status().isBadRequest());
        for (var request : java.util.List.of(get("/api/v1/employees/logs"), put("/api/v1/employees/settings"))) {
            mvc.perform(request).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_NOT_EXIST"));
            mvc.perform(request.header("Authorization", bearer(employee(EmployeeRole.REVIEWER).getId(),
                            "EMPLOYEE", "REVIEWER", 600))).andExpect(status().isForbidden());
        }
    }

    private Employee employee(EmployeeRole role) {
        return employees.saveAndFlush(Employee.builder().employeeNumber("OPS-" + UUID.randomUUID())
                .name("운영 테스트 직원").role(role).build());
    }

    private String bearer(Long id, String type, String role, long secondsToExpiry) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().subject(type + ":" + id).claim("accountType", type)
                .claim("role", role).issuedAt(now.minusSeconds(600)).expiresAt(now.plusSeconds(secondsToExpiry)).build();
        return "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
