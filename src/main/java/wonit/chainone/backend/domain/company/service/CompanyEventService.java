package wonit.chainone.backend.domain.company.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.dto.request.CompanyEventRequest;
import wonit.chainone.backend.domain.company.dto.response.CompanyEventResponse;
import wonit.chainone.backend.domain.company.dto.response.CounterpartyResponse;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CompanyEvent;
import wonit.chainone.backend.domain.company.enums.AlertStage;
import wonit.chainone.backend.domain.company.enums.CompanyEventType;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.exception.LoanMonitoringErrorCode;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.company.repository.CompanyEventRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.service.EmployeeResolver;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CompanyEventService {
    // 즉시 경보 점수는 위험 단계 기준(70점)이다. 이벤트 가중치와 함께 설정값 테이블이 생기면 그쪽에서 받는다
    static final BigDecimal ALERT_STAGE_SCORE = AlertStage.DANGER.getMinimumScore();
    static final BigDecimal EVENT_WEIGHT = new BigDecimal("30");
    static final BigDecimal MAX_SCORE = new BigDecimal("100");
    // 이벤트 등록 화면의 기업 검색 결과 최대 개수
    static final int COMPANY_SEARCH_LIMIT = 20;

    private final CompanyEventRepository eventRepository;
    private final CompanyRepository companyRepository;
    private final AlertRepository alertRepository;
    private final LogRepository logRepository;
    private final EmployeeResolver employeeResolver;

    public List<CompanyEventResponse> events(String companyName, Jwt jwt) {
        employeeResolver.require(jwt);
        String keyword = companyName == null || companyName.isBlank() ? null : companyName.trim();
        return eventRepository.search(keyword).stream().map(CompanyEventResponse::from).toList();
    }

    /** 이벤트를 등록할 기업 검색: 가입 승인된 기업 중 기업명 또는 사업자번호 일부로 (최대 20곳) */
    public List<CounterpartyResponse> searchCompanies(String keyword, Jwt jwt) {
        employeeResolver.require(jwt);
        String query = keyword == null ? "" : keyword.trim();
        // 숫자·하이픈만 입력하면 사업자번호로도 찾는다 (하이픈은 무시)
        String digits = query.matches("[0-9-]+") ? query.replace("-", "") : "";
        return companyRepository.searchEventTargets(CompanyStatus.APPROVED, query, digits,
                PageRequest.of(0, COMPANY_SEARCH_LIMIT));
    }

    @Transactional
    public CompanyEventResponse register(CompanyEventRequest request, Jwt jwt) {
        Employee employee = employeeResolver.require(jwt);
        if (request.occurredOn().isAfter(LocalDate.now())) {
            throw new GeneralException(LoanMonitoringErrorCode.OCCURRED_ON_IN_FUTURE);
        }
        Company company = companyRepository.findById(request.companyId())
                .orElseThrow(() -> new GeneralException(LoanMonitoringErrorCode.COMPANY_NOT_FOUND));

        CompanyEvent event = eventRepository.saveAndFlush(CompanyEvent.builder()
                .company(company)
                .employee(employee)
                .eventType(request.eventType())
                .occurredOn(request.occurredOn())
                .build());
        applyToAlert(company, event);
        logRepository.save(Log.builder()
                .actionType(LogActionType.REGISTER_EVENT)
                .outcome(LogOutcome.SUCCESS)
                .reason(request.eventType().name())
                .targetId(event.getId())
                .company(company)
                .employee(employee)
                .build());
        return CompanyEventResponse.from(event);
    }

    /**
     * 이벤트를 그 기업의 진행 중인 경보 점수에 반영한다. 진행 중인 경보가 없으면 새로 만든다.
     * 부도·회생 신청·휴업·폐업은 점수와 관계없이 위험 단계(70점) 이상으로 올리고,
     * 체납·신용등급 하락은 이벤트 가중치를 더한다(최대 100점). 합병은 점수에 넣지 않는다.
     */
    private void applyToAlert(Company company, CompanyEvent event) {
        CompanyEventType type = event.getEventType();
        if (!type.isImmediateAlert() && !type.isScored()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        // 잠금을 기다리는 동안 배치가 경보를 해제했을 수 있으니, 잠근 뒤 다시 진행 중인지 확인한다
        Alert alert = alertRepository.findActiveByCompanyForUpdate(company.getId(), now, PageRequest.of(0, 1))
                .stream().filter(candidate -> candidate.isActive(LocalDateTime.now())).findFirst()
                .orElseGet(() -> alertRepository.save(Alert.builder()
                        .company(company).totalScore(BigDecimal.ZERO).build()));
        BigDecimal current = alert.getTotalScore() == null ? BigDecimal.ZERO : alert.getTotalScore();
        BigDecimal score = type.isImmediateAlert()
                ? current.max(ALERT_STAGE_SCORE)
                : current.add(EVENT_WEIGHT).min(MAX_SCORE);
        String reason = "이벤트: " + type.getLabel() + " (" + event.getOccurredOn() + ")";
        alert.applySignal(score, reason);
    }
}
