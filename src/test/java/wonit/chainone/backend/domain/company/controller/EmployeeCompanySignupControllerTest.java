package wonit.chainone.backend.domain.company.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.company.service.EmployeeCompanySignupService;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.employee.service.EmployeeOperationsAccess;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogTargetType;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;
import wonit.chainone.backend.domain.term.repository.TermRepository;
import wonit.chainone.backend.domain.term.repository.CompanyTermRepository;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(EmployeeCompanySignupController.class)
@ContextConfiguration(classes = EmployeeCompanySignupControllerTest.TestApplication.class)
@Import({EmployeeCompanySignupController.class, EmployeeCompanySignupService.class, EmployeeOperationsAccess.class,
        SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=signup-test-secret-at-least-32-bytes")
class EmployeeCompanySignupControllerTest {
    private static final String LIST = "/api/v1/employees/companies/signups";
    private static final String DETAIL = "/api/v1/employees/companies/12/signup";
    private static final String APPROVE = "/api/v1/employees/companies/12/approve";
    private static final String REJECT = "/api/v1/employees/companies/12/reject";
    private static final String REJECTION = """
            {"reason":"  사업자 정보 불일치  "}
            """;
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    @MockitoBean CompanyRepository companies;
    @MockitoBean CompanyTermRepository consents;
    @MockitoBean TermRepository terms;
    @MockitoBean EmployeeRepository employees;
    @MockitoBean LogRepository logs;
    private Company company;

    @BeforeEach
    void setUp() {
        Employee admin = Employee.builder().employeeNumber("OPS-1").name("운영자").role(EmployeeRole.ADMIN).build();
        ReflectionTestUtils.setField(admin, "id", 1L);
        when(employees.findById(1L)).thenReturn(Optional.of(admin));
        company = Company.builder().companyName("대광금속").loginId("daegwang01")
                .password("must-never-be-exposed").businessNumber("123-45-67890").ceoName("정대광")
                .industry("금속 가공").postalCode("15588").address("안산시").addressDetail("2동")
                .contactName("김민수").contactDepartmentPosition("영업 / 과장")
                .contactPhone("010-2345-6789").contactEmail("dk@example.com").status(CompanyStatus.PENDING).build();
        ReflectionTestUtils.setField(company, "id", 12L);
        ReflectionTestUtils.setField(company, "createdAt", LocalDateTime.parse("2026-12-02T10:00:00"));
        when(companies.findById(12L)).thenReturn(Optional.of(company));
        when(companies.findSignupApplications(anyCollection(), anyString())).thenReturn(List.of(company));
    }

    @Test
    void listUsesDocumentedEnvelopeAndExcludesCredentials() throws Exception {
        mvc.perform(get(LIST).param("status", " PENDING,REJECTED,PENDING ").param("companyName", " 금속 ")
                        .header("Authorization", token("EMPLOYEE", "ADMIN", 300)))
                .andExpect(status().isOk()).andExpect(content().json("""
                        {"isSuccess":true,"code":"COMMON2000","message":"성공적으로 처리되었습니다.","error":null,
                         "result":[{"companyId":12,"companyName":"대광금속","loginId":"daegwang01",
                          "businessNo":"123-45-67890","ceoName":"정대광","industry":"금속 가공",
                          "createdAt":"2026-12-02T10:00:00","optionalConsents":{"financialInfo":false,"creditInfo":false},
                          "status":"PENDING","decidedAt":null,"decidedBy":null,"rejectReason":null}]}
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
        verify(companies).findSignupApplications(List.of(CompanyStatus.PENDING, CompanyStatus.REJECTED), "금속");
        verify(logs, never()).saveAndFlush(any());
    }

    @Test
    void detailReturnsDocumentedFieldsAndWritesAudit() throws Exception {
        Term term = Term.builder().termType("SERVICE").termTitle("서비스 이용약관").required(true).active(true).build();
        ReflectionTestUtils.setField(term, "id", 1L);
        when(terms.findAllByActiveTrue()).thenReturn(List.of(term));
        when(consents.findSignupConsents(List.of(12L))).thenReturn(List.of(
                CompanyTerm.builder().company(company).term(term).agreed(true).build()));
        mvc.perform(get(DETAIL).param("reason", "가입 심사").header("Authorization", token("EMPLOYEE", "ADMIN", 300)))
                .andExpect(status().isOk()).andExpect(content().json("""
                        {"isSuccess":true,"code":"COMMON2000","message":"성공적으로 처리되었습니다.","error":null,
                         "result":{"companyId":12,"createdAt":"2026-12-02T10:00:00","status":"PENDING",
                          "companyName":"대광금속","businessNo":"123-45-67890","ceoName":"정대광","industry":"금속 가공",
                          "postalCode":"15588","address":"안산시","addressDetail":"2동","contactName":"김민수",
                          "contactDepartmentPosition":"영업 / 과장","contactPhone":"010-2345-6789","contactEmail":"dk@example.com",
                          "loginId":"daegwang01","terms":[{"termId":1,"termTitle":"서비스 이용약관","required":true,"agreed":true}],
                          "notifications":null,"checks":[{"label":"사업자등록번호 형식","result":"정상","ok":true},
                          {"label":"같은 사업자등록번호로 가입한 기업","result":"없음","ok":true},
                          {"label":"필수 약관 동의","result":"1개 모두 동의","ok":true},
                          {"label":"아이디 중복","result":"없음","ok":true}]}}
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
        verify(logs).saveAndFlush(argThat((Log log) -> log.getTargetType() == LogTargetType.COMPANY_SIGNUP
                && log.getTargetId().equals(12L) && log.getCompany().getId().equals(12L)
                && log.getEmployee().getId().equals(1L) && log.getReason().equals("가입 심사")));
    }

    @ParameterizedTest
    @ValueSource(strings = {LIST, DETAIL})
    void authenticationErrorsAreClassifiedForBothEndpoints(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_NOT_EXIST"));
        mvc.perform(get(path).header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
        mvc.perform(get(path).header("Authorization", token("EMPLOYEE", "ADMIN", -300)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
        verifyNoInteractions(companies, consents, terms, employees, logs);
    }

    @ParameterizedTest
    @CsvSource({LIST+",EMPLOYEE,REVIEWER", DETAIL+",EMPLOYEE,REVIEWER", LIST+",COMPANY,COMPANY", DETAIL+",COMPANY,COMPANY"})
    void otherRolesCannotInspectSignupData(String path, String type, String role) throws Exception {
        mvc.perform(get(path).param("reason", "가입 심사").header("Authorization", token(type, role, 300)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        verifyNoInteractions(companies, consents, terms, employees, logs);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "pending", "UNKNOWN", "PENDING,", ",PENDING", "PENDING,,APPROVED"})
    void invalidStatusesAreBadRequests(String value) throws Exception {
        mvc.perform(get(LIST).param("status", value).header("Authorization", token("EMPLOYEE", "ADMIN", 300)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON4000"));
        verifyNoInteractions(companies, consents, terms, logs);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "임의 사유", "LIMIT_REVIEW"})
    void missingOrUnsupportedReasonIsBadRequest(String reason) throws Exception {
        var request = get(DETAIL).header("Authorization", token("EMPLOYEE", "ADMIN", 300));
        if (reason != null) request.param("reason", reason);
        mvc.perform(request).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON4000"));
        verifyNoInteractions(companies, consents, terms, logs);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "invalid", "9223372036854775808"})
    void invalidCompanyIdIsBadRequest(String id) throws Exception {
        mvc.perform(get("/api/v1/employees/companies/"+id+"/signup").param("reason", "가입 심사")
                        .header("Authorization", token("EMPLOYEE", "ADMIN", 300)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON4000"));
        verifyNoInteractions(companies, consents, terms, logs);
    }

    @Test
    void missingCompanyReturnsUserNotFoundWithoutAudit() throws Exception {
        when(companies.findById(12L)).thenReturn(Optional.empty());
        mvc.perform(get(DETAIL).param("reason", "가입 심사").header("Authorization", token("EMPLOYEE", "ADMIN", 300)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("USER_4041"));
        verifyNoInteractions(consents, terms, logs);
    }

    @Test
    void auditStorageFailureCannotReturnSuccessfulDetail() throws Exception {
        when(logs.saveAndFlush(any())).thenThrow(new IllegalStateException("simulated storage failure"));
        mvc.perform(get(DETAIL).param("reason", "가입 심사").header("Authorization", token("EMPLOYEE", "ADMIN", 300)))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("SERVER_5001"))
                .andExpect(jsonPath("$.result").value(nullValue()));
    }

    @Test
    void administratorClaimDoesNotOverrideActualReviewerRole() throws Exception {
        when(employees.findById(1L)).thenReturn(Optional.of(Employee.builder().role(EmployeeRole.REVIEWER).build()));
        mvc.perform(get(LIST).header("Authorization", token("EMPLOYEE", "ADMIN", 300)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        verifyNoInteractions(companies, consents, terms, logs);
    }

    @ParameterizedTest
    @CsvSource({APPROVE + ",APPROVED", REJECT + ",REJECTED"})
    void decisionsReturnTheirDocumentedResponse(String path, CompanyStatus decision) throws Exception {
        when(companies.findCompanyForUpdate(12L)).thenReturn(Optional.of(company));
        when(logs.saveAndFlush(any(Log.class))).thenAnswer(invocation -> {
            Log log = invocation.getArgument(0);
            ReflectionTestUtils.setField(log, "createdAt", LocalDateTime.parse("2026-12-02T11:00:00"));
            return log;
        });
        boolean rejected = decision == CompanyStatus.REJECTED;
        var response = mvc.perform(post(path).header("Authorization", token("EMPLOYEE", "ADMIN", 300))
                        .contentType(MediaType.APPLICATION_JSON).content(rejected ? REJECTION : ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("COMMON2000"))
                .andExpect(jsonPath("$.result.companyId").value(12))
                .andExpect(jsonPath("$.result.status").value(decision.name()))
                .andExpect(jsonPath("$.result.decidedAt").value("2026-12-02T11:00:00"))
                .andExpect(jsonPath("$.result.decidedBy").value("운영자"));
        if (rejected) {
            response.andExpect(jsonPath("$.result.rejectReason").value("사업자 정보 불일치"));
        } else {
            response.andExpect(jsonPath("$.result.rejectReason").doesNotHaveJsonPath());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{}", "{\"reason\":null}", "{\"reason\":\"   \"}"})
    void rejectionRequiresANonBlankReason(String body) throws Exception {
        mvc.perform(post(REJECT).header("Authorization", token("EMPLOYEE", "ADMIN", 300))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON4000"));
        verifyNoInteractions(companies, logs);
    }

    @Test
    void rejectionReasonCannotExceedTheAuditColumnLength() throws Exception {
        mvc.perform(post(REJECT).header("Authorization", token("EMPLOYEE", "ADMIN", 300))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"" + "가".repeat(256) + "\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON4000"));
        verifyNoInteractions(companies, logs);
    }

    @ParameterizedTest
    @ValueSource(strings = {APPROVE, REJECT})
    void decisionsRequireAdministratorAndClassifyAuthenticationErrors(String path) throws Exception {
        var missing = post(path);
        mvc.perform(missing).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_NOT_EXIST"));
        mvc.perform(post(path).header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
        mvc.perform(post(path).header("Authorization", token("EMPLOYEE", "ADMIN", -300)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
        mvc.perform(post(path).header("Authorization", token("EMPLOYEE", "REVIEWER", 300)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mvc.perform(post(path).header("Authorization", token("COMPANY", "COMPANY", 300)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        verifyNoInteractions(employees, companies, logs);
    }

    @ParameterizedTest
    @ValueSource(strings = {APPROVE, REJECT})
    void decidingMissingCompanyReturnsNotFound(String path) throws Exception {
        mvc.perform(post(path).header("Authorization", token("EMPLOYEE", "ADMIN", 300))
                        .contentType(MediaType.APPLICATION_JSON).content(path.equals(REJECT) ? REJECTION : ""))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("USER_4041"));
        verifyNoInteractions(logs);
    }

    @ParameterizedTest
    @CsvSource({APPROVE + ",APPROVED", APPROVE + ",REJECTED", REJECT + ",APPROVED", REJECT + ",REJECTED"})
    void decidingAnApplicationTwiceReturnsConflictWithoutWritingAudit(String path, CompanyStatus currentStatus)
            throws Exception {
        ReflectionTestUtils.setField(company, "status", currentStatus);
        when(companies.findCompanyForUpdate(12L)).thenReturn(Optional.of(company));
        mvc.perform(post(path).header("Authorization", token("EMPLOYEE", "ADMIN", 300))
                        .contentType(MediaType.APPLICATION_JSON).content(path.equals(REJECT) ? REJECTION : ""))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SIGNUP_STATUS_CONFLICT"));
        verifyNoInteractions(logs);
    }

    private String token(String type, String role, long expiresIn) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().subject(type+":1").claim("accountType", type).claim("role", role)
                .issuedAt(now.minusSeconds(600)).expiresAt(now.plusSeconds(expiresIn)).build();
        return "Bearer "+encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
