package wonit.chainone.backend.domain.company.repository;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

import jakarta.persistence.EntityManager;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import wonit.chainone.backend.BackendApplication;
import wonit.chainone.backend.domain.company.dto.response.SignupApplicationSummaryResponse;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.exception.CompanySignupErrorCode;
import wonit.chainone.backend.domain.company.service.EmployeeCompanySignupService;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.employee.service.EmployeeOperationsAccess;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.enums.LogTargetType;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;
import wonit.chainone.backend.domain.term.repository.TermRepository;
import wonit.chainone.backend.domain.term.repository.CompanyTermRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@DataJpaTest
@ContextConfiguration(classes = BackendApplication.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({EmployeeCompanySignupService.class, EmployeeOperationsAccess.class})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:signup_operations;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
        "spring.datasource.password=", "spring.jpa.hibernate.ddl-auto=create-drop"
})
class EmployeeCompanySignupRepositoryTest {
    @Autowired EmployeeCompanySignupService service;
    @Autowired CompanyRepository companies;
    @Autowired EmployeeRepository employees;
    @Autowired TermRepository terms;
    @Autowired CompanyTermRepository consents;
    @MockitoSpyBean LogRepository logs;
    @Autowired EntityManager entityManager;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    void searchFiltersMultipleStatusesLiterallyAndSortsNewestFirst() {
        Employee admin = admin();
        Company first = company("Alpha% Shop", CompanyStatus.PENDING, "1111111111");
        Company second = company("ALPHA% Factory", CompanyStatus.REJECTED, "2222222222");
        company("Alpha% Approved", CompanyStatus.APPROVED, "3333333333");
        company("Alpha ordinary", CompanyStatus.PENDING, "4444444444");
        var result = service.findSignups(jwt(admin), "PENDING,REJECTED", " alpha% ");
        assertThat(result).extracting(SignupApplicationSummaryResponse::companyId)
                .containsExactly(second.getId(), first.getId());
        assertThat(service.findSignups(jwt(admin), null, "")).hasSize(4);
        assertThat(service.findSignups(jwt(admin), null, "_")).isEmpty();
        assertThat(logs.count()).isZero();
    }

    @Test
    void optionalConsentsUseActiveOptionalTermsAndSupportLegacyTitles() {
        Employee admin = admin();
        Company company = company("Consents", CompanyStatus.PENDING, "1111111111");
        agree(company, term("FINANCIAL_INFO", "금융 설정", false, true), true);
        agree(company, term("LEGACY_CREDIT", "신용정보 제공 동의 (리스크 경보 목적)", false, true), true);
        agree(company, term("CREDIT_INFO", "금융거래정보 제공 동의", false, false), true);
        var result = service.findSignups(jwt(admin), null, "").getFirst().optionalConsents();
        assertThat(result.financialInfo()).isTrue();
        assertThat(result.creditInfo()).isTrue();
    }

    @Test
    void missingDeniedInactiveAndRequiredTermsDoNotImplyOptionalConsent() {
        Employee admin = admin();
        Company company = company("Consents", CompanyStatus.PENDING, "1111111111");
        agree(company, term("FINANCIAL_INFO", "금융거래정보 제공 동의", false, true), false);
        agree(company, term("FINANCIAL_INFO", "금융거래정보 제공 동의", false, false), true);
        agree(company, term("CREDIT_INFO", "신용정보 제공 동의", true, true), true);
        var result = service.findSignups(jwt(admin), null, "").getFirst().optionalConsents();
        assertThat(result.financialInfo()).isFalse();
        assertThat(result.creditInfo()).isFalse();
    }

    @Test
    void signupDecisionsIgnoreUnclassifiedLoanLogsViewsFailuresAndWrongTargets() {
        Employee admin = admin();
        Company company = company("Approved", CompanyStatus.APPROVED, "1111111111");
        Log old = log(company, admin, LogActionType.APPROVE, LogOutcome.SUCCESS, LogTargetType.COMPANY_SIGNUP,
                company.getId(), "old");
        Log latest = log(company, admin, LogActionType.APPROVE, LogOutcome.SUCCESS, LogTargetType.COMPANY_SIGNUP,
                company.getId(), "latest");
        LocalDateTime sameTime = LocalDateTime.of(2026, 12, 1, 12, 0);
        ReflectionTestUtils.setField(old, "createdAt", sameTime);
        ReflectionTestUtils.setField(latest, "createdAt", sameTime);
        log(company, admin, LogActionType.REJECT, LogOutcome.SUCCESS, null, company.getId(), "loan rejection");
        log(company, admin, LogActionType.VIEW_EVALUATION, LogOutcome.SUCCESS, LogTargetType.COMPANY_SIGNUP,
                company.getId(), "view");
        log(company, admin, LogActionType.REJECT, LogOutcome.CONFLICT, LogTargetType.COMPANY_SIGNUP,
                company.getId(), "failed rejection");
        log(company, admin, LogActionType.REJECT, LogOutcome.SUCCESS, LogTargetType.COMPANY_SIGNUP,
                company.getId()+1000, "different target");
        entityManager.flush();
        entityManager.clear();
        assertThat(logs.findLatestSignupDecisions(List.of(company.getId()), LogTargetType.COMPANY_SIGNUP))
                .extracting(Log::getId).containsExactly(latest.getId());
        var result = service.findSignups(jwt(admin), null, "").getFirst();
        assertThat(result.decidedAt()).isEqualTo(sameTime);
        assertThat(result.decidedBy()).isEqualTo("운영 담당자");
        assertThat(result.rejectReason()).isNull();
    }

    @Test
    void rejectedSignupReturnsItsDecisionAndPendingSignupHasNoDecision() {
        Employee admin = admin();
        Company rejected = company("Rejected", CompanyStatus.REJECTED, "1111111111");
        Company pending = company("Pending", CompanyStatus.PENDING, "2222222222");
        log(rejected, admin, LogActionType.REJECT, LogOutcome.SUCCESS, LogTargetType.COMPANY_SIGNUP,
                rejected.getId(), "정보 불일치");
        log(pending, admin, LogActionType.APPROVE, LogOutcome.SUCCESS, LogTargetType.COMPANY_SIGNUP,
                pending.getId(), "stale approval");
        var result = service.findSignups(jwt(admin), null, "");
        var rejection = result.stream().filter(item -> item.companyId().equals(rejected.getId())).findFirst().orElseThrow();
        var waiting = result.stream().filter(item -> item.companyId().equals(pending.getId())).findFirst().orElseThrow();
        assertThat(rejection.rejectReason()).isEqualTo("정보 불일치");
        assertThat(rejection.decidedAt()).isNotNull();
        assertThat(waiting.decidedAt()).isNull();
        assertThat(waiting.decidedBy()).isNull();
    }

    @Test
    void detailCombinesHistoricalTermsAndCurrentRequiredChecksAndNormalizesDuplicateNumbers() {
        Employee admin = admin();
        Company company = company("Applicant", CompanyStatus.PENDING, "1234567890");
        company("Duplicate normalized number", CompanyStatus.APPROVED, "123-45-67890");
        Term required = term("SERVICE", "서비스 이용약관", true, true);
        term("PRIVACY", "개인정보 동의", true, true);
        agree(company, required, true);
        agree(company, term("OLD", "과거 약관", false, false), true);
        var detail = service.findSignup(jwt(admin), company.getId(), "가입 심사");
        assertThat(detail.terms()).hasSize(3);
        assertThat(detail.terms()).anyMatch(item -> item.termTitle().equals("과거 약관") && item.agreed());
        assertThat(detail.checks().get(0).ok()).isTrue();
        assertThat(detail.checks().get(1).ok()).isFalse();
        assertThat(detail.checks().get(2).ok()).isFalse();
        assertThat(detail.checks().get(2).result()).isEqualTo("2개 중 1개 동의");
        assertThat(detail.checks().get(3).ok()).isTrue();
        assertThat(detail.notifications()).isNull();
    }

    @Test
    void everyValidDetailViewCreatesItsOwnClassifiedAuditRecord() {
        Employee admin = admin();
        Company company = company("Applicant", CompanyStatus.PENDING, "1111111111");
        for (String reason : List.of("가입 심사", "고객 문의 대응", "사후 점검")) {
            service.findSignup(jwt(admin), company.getId(), reason);
        }
        entityManager.flush();
        entityManager.clear();
        assertThat(logs.findAll()).hasSize(3).allSatisfy(log -> {
            assertThat(log.getTargetType()).isEqualTo(LogTargetType.COMPANY_SIGNUP);
            assertThat(log.getTargetId()).isEqualTo(company.getId());
            assertThat(log.getEmployee().getId()).isEqualTo(admin.getId());
            assertThat(log.getActionType()).isEqualTo(LogActionType.VIEW_EVALUATION);
            assertThat(log.getOutcome()).isEqualTo(LogOutcome.SUCCESS);
        });
    }

    @Test
    void localSwaggerFixtureCanBeAppliedTwiceWithoutOverwritingData() throws Exception {
        String script = Files.readString(Path.of("docs/sql/20261202_seed_bank_operations_local.sql"))
                .replaceAll("(?m)^--.*$", "");
        for (int run = 0; run < 2; run++) {
            for (String statement : script.split(";")) {
                if (!statement.isBlank()) entityManager.createNativeQuery(statement).executeUpdate();
            }
        }
        entityManager.clear();
        assertThat(employees.count()).isEqualTo(2);
        assertThat(companies.count()).isEqualTo(3);
        Employee admin = employees.findByEmployeeNumber("ops_admin_33").orElseThrow();
        assertThat(new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder()
                .matches("Chainone123!", admin.getPassword())).isTrue();
        assertThat(service.findSignups(jwt(admin), "PENDING", "운영테스트")).hasSize(1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void aFailureAfterAuditInsertRollsBackTheWrittenRecord() {
        var transaction = new TransactionTemplate(transactionManager);
        Seed seed = transaction.execute(status -> {
            Employee admin = admin();
            Company company = company("Rollback", CompanyStatus.PENDING, "1111111111");
            return new Seed(admin.getId(), company.getId());
        });
        try {
            doAnswer(invocation -> {
                entityManager.persist(invocation.getArgument(0, Log.class));
                entityManager.flush();
                throw new IllegalStateException("simulated failure after insert");
            }).when(logs).saveAndFlush(any(Log.class));
            assertThatThrownBy(() -> service.findSignup(jwt(seed.employeeId()), seed.companyId(), "가입 심사"))
                    .isInstanceOf(IllegalStateException.class);
            transaction.executeWithoutResult(status -> assertThat(logs.count()).isZero());
        } finally {
            reset(logs);
            transaction.executeWithoutResult(status -> {
                companies.deleteById(seed.companyId());
                employees.deleteById(seed.employeeId());
            });
        }
    }

    @Test
    void persistedDecisionsAppearInSignupList() {
        Employee admin = admin();
        Company pendingApproval = company("Approval", CompanyStatus.PENDING, "1111111111");
        Company pendingRejection = company("Rejection", CompanyStatus.PENDING, "2222222222");
        var approval = service.approveSignup(jwt(admin), pendingApproval.getId());
        var rejection = service.rejectSignup(jwt(admin), pendingRejection.getId(), "정보 불일치");
        entityManager.clear();

        assertThat(approval.decidedAt()).isNotNull();
        assertThat(rejection.decidedAt()).isNotNull();
        assertThat(service.findSignups(jwt(admin), "PENDING", "")).isEmpty();
        var approved = service.findSignups(jwt(admin), "APPROVED", "").getFirst();
        assertThat(approved.companyId()).isEqualTo(approval.companyId());
        assertThat(approved.decidedBy()).isEqualTo(admin.getName());
        assertThat(approved.decidedAt()).isNotNull();
        assertThat(approved.rejectReason()).isNull();
        var rejected = service.findSignups(jwt(admin), "REJECTED", "").getFirst();
        assertThat(rejected.companyId()).isEqualTo(rejection.companyId());
        assertThat(rejected.decidedBy()).isEqualTo(admin.getName());
        assertThat(rejected.decidedAt()).isNotNull();
        assertThat(rejected.rejectReason()).isEqualTo("정보 불일치");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentApprovalAndRejectionCommitOnlyOneDecision() throws Exception {
        var transaction = new TransactionTemplate(transactionManager);
        Seed seed = transaction.execute(status -> new Seed(admin().getId(),
                company("Concurrent decision", CompanyStatus.PENDING, "1111111111").getId()));
        var start = new CountDownLatch(1);
        var ready = new CountDownLatch(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var approval = executor.submit(() -> attemptDecision(seed, true, ready, start));
            var rejection = executor.submit(() -> attemptDecision(seed, false, ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            var outcomes = List.of(approval.get(10, TimeUnit.SECONDS), rejection.get(10, TimeUnit.SECONDS));

            transaction.executeWithoutResult(status -> {
                CompanyStatus savedStatus = companies.findById(seed.companyId()).orElseThrow().getStatus();
                assertThat(savedStatus).isIn(CompanyStatus.APPROVED, CompanyStatus.REJECTED);
                assertThat(outcomes).containsExactlyInAnyOrder(savedStatus.name(), "SIGNUP_STATUS_CONFLICT");
                assertThat(logs.findAll()).singleElement().satisfies(log -> {
                    boolean approved = savedStatus == CompanyStatus.APPROVED;
                    assertThat(log.getActionType()).isEqualTo(approved ? LogActionType.APPROVE : LogActionType.REJECT);
                    assertThat(log.getTargetType()).isEqualTo(LogTargetType.COMPANY_SIGNUP);
                    assertThat(log.getTargetId()).isEqualTo(seed.companyId());
                    assertThat(log.getEmployee().getId()).isEqualTo(seed.employeeId());
                    assertThat(log.getOutcome()).isEqualTo(LogOutcome.SUCCESS);
                    assertThat(log.getReason()).isEqualTo(approved ? null : "정보 불일치");
                });
            });
        } finally {
            transaction.executeWithoutResult(status -> {
                logs.deleteAllInBatch();
                companies.deleteById(seed.companyId());
                employees.deleteById(seed.employeeId());
            });
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void auditFailureRollsBackSignupDecisionAndAudit(boolean approve) {
        var transaction = new TransactionTemplate(transactionManager);
        Seed seed = transaction.execute(status -> new Seed(admin().getId(),
                company("Failed decision", CompanyStatus.PENDING, "1111111111").getId()));
        try {
            doAnswer(invocation -> {
                entityManager.persist(invocation.getArgument(0, Log.class));
                entityManager.flush();
                throw new IllegalStateException("simulated failure after insert");
            }).when(logs).saveAndFlush(any(Log.class));
            assertThatThrownBy(() -> decide(seed, approve)).isInstanceOf(IllegalStateException.class);
            transaction.executeWithoutResult(status -> {
                assertThat(companies.findById(seed.companyId()).orElseThrow().getStatus()).isEqualTo(CompanyStatus.PENDING);
                assertThat(logs.count()).isZero();
            });
        } finally {
            reset(logs);
            transaction.executeWithoutResult(status -> {
                companies.deleteById(seed.companyId());
                employees.deleteById(seed.employeeId());
            });
        }
    }

    private String attemptDecision(Seed seed, boolean approve, CountDownLatch ready, CountDownLatch start)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("concurrent decision test did not start");
        }
        try {
            return decide(seed, approve).name();
        } catch (GeneralException exception) {
            assertThat(exception.getErrorCode()).isEqualTo(CompanySignupErrorCode.SIGNUP_STATUS_CONFLICT);
            return exception.getErrorCode().getCode();
        }
    }

    private CompanyStatus decide(Seed seed, boolean approve) {
        Jwt principal = jwt(seed.employeeId());
        if (approve) {
            return service.approveSignup(principal, seed.companyId()).status();
        }
        return service.rejectSignup(principal, seed.companyId(), "정보 불일치").status();
    }

    private Employee admin() {
        return employees.saveAndFlush(Employee.builder().employeeNumber("OPS-"+UUID.randomUUID())
                .name("운영 담당자").role(EmployeeRole.ADMIN).build());
    }

    private Company company(String name, CompanyStatus status, String number) {
        return companies.saveAndFlush(Company.builder().companyName(name).loginId("test-"+UUID.randomUUID())
                .password("unused").businessNumber(number).status(status).build());
    }

    private Term term(String type, String title, boolean required, boolean active) {
        return terms.saveAndFlush(Term.builder().termType(type).termTitle(title).version("1")
                .required(required).active(active).build());
    }

    private void agree(Company company, Term term, boolean agreed) {
        consents.saveAndFlush(CompanyTerm.builder().company(company).term(term).agreed(agreed).build());
    }

    private Log log(Company company, Employee employee, LogActionType action, LogOutcome outcome,
                    LogTargetType type, Long targetId, String reason) {
        return logs.saveAndFlush(Log.builder().company(company).employee(employee).actionType(action)
                .outcome(outcome).targetType(type).targetId(targetId).reason(reason).build());
    }

    private Jwt jwt(Employee employee) {
        return jwt(employee.getId());
    }

    private Jwt jwt(Long employeeId) {
        return Jwt.withTokenValue("service-test").header("alg", "HS256").subject("EMPLOYEE:"+employeeId)
                .claim("accountType", "EMPLOYEE").claim("role", "ADMIN").build();
    }

    private record Seed(Long employeeId, Long companyId) {
    }
}
