package wonit.chainone.backend.domain.company.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.dto.response.RiskAlertResponses.Action;
import wonit.chainone.backend.domain.company.dto.response.RiskAlertResponses.Propagation;
import wonit.chainone.backend.domain.company.dto.response.RiskAlertResponses.RiskAlert;
import wonit.chainone.backend.domain.company.dto.response.RiskAlertResponses.RiskAlertDetail;
import wonit.chainone.backend.domain.company.dto.response.RiskAlertResponses.RiskAlertList;
import wonit.chainone.backend.domain.company.dto.response.RiskAlertResponses.Signal;
import wonit.chainone.backend.domain.company.dto.response.RiskAlertResponses.Stages;
import wonit.chainone.backend.domain.company.dto.response.RiskAlertResponses.Stats;
import wonit.chainone.backend.domain.company.dto.response.RiskAlertResponses.Weights;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.company.enums.AlertStage;
import wonit.chainone.backend.domain.company.exception.LoanMonitoringErrorCode;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.service.EmployeeResolver;
import wonit.chainone.backend.domain.loan.exception.LoanErrorCode;
import wonit.chainone.backend.domain.loan.repository.EmployeeLoanQueryRepository;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderNetworkRepository;
import wonit.chainone.backend.global.exception.GeneralException;

/**
 * 여신 리스크 경보 목록·상세.
 * alert.reasons(근거를 줄바꿈으로 이은 문자열)를 신호로 나누고, 거래 관계를 따라 위쪽 기업으로의 전이를 계산한다.
 * 경보 가중치는 운영 설정 테이블이 생기기 전까지 노션 명세 값을 상수로 둔다(이벤트는 CompanyEventService와 같은 30점).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmployeeRiskAlertService {
    static final Weights WEIGHTS = new Weights(40, 20, 20, 10, CompanyEventService.EVENT_WEIGHT.intValue());
    static final Stages STAGES = new Stages(AlertStage.CAUTION.getMinimumScore().intValue(),
            AlertStage.DANGER.getMinimumScore().intValue());
    /** 전이를 따라 올라가는 최대 단계 */
    static final int MAX_DISTANCE = 3;
    static final List<String> VIEW_REASONS = List.of("승인 심사", "사후관리", "고객 문의 대응");
    static final List<String> IMMEDIATE_EVENTS = List.of("부도", "회생", "휴업", "폐업");
    private static final Pattern POINTS = Pattern.compile("\\s*\\(\\+(\\d+)\\)\\s*$");
    private static final Pattern AI_SCORE = Pattern.compile("(\\d+)점");

    private final AlertRepository alertRepository;
    private final OrderNetworkRepository orderRepository;
    private final EmployeeLoanQueryRepository loanRepository;
    private final LogRepository logRepository;
    private final EmployeeResolver employeeResolver;
    private final CompanyRepository companyRepository;

    public RiskAlertList alerts(Jwt jwt) {
        employeeResolver.require(jwt);
        LocalDateTime now = LocalDateTime.now();
        List<Alert> active = alertRepository.findActivePreview(now, PageRequest.of(0, 500)).stream()
                .filter(alert -> AlertStage.isAlert(alert.getTotalScore()))
                .toList();
        Map<Long, List<Action>> actions = actions(active.stream().map(Alert::getId).toList());
        List<RiskAlert> alerts = active.stream()
                .map(alert -> toRiskAlert(alert, actions.getOrDefault(alert.getId(), List.of())))
                .sorted(Comparator.comparingInt((RiskAlert alert) -> stageOrder(alert.stage())).reversed()
                        .thenComparing(Comparator.comparingInt(RiskAlert::score).reversed()))
                .toList();

        LocalDateTime weekAgo = now.minusDays(7);
        long newSignals = active.stream().filter(alert -> alert.getCreatedAt() != null
                && alert.getCreatedAt().isAfter(weekAgo)).count()
                + logRepository.countByActionTypeSince(LogActionType.REGISTER_EVENT, weekAgo);
        Stats stats = new Stats(
                alerts.stream().map(RiskAlert::companyId).distinct().count(),
                alerts.stream().filter(alert -> AlertStage.DANGER.getLabel().equals(alert.stage())).count(),
                newSignals,
                logRepository.countByActionTypeSince(LogActionType.ALERT_ACTION, weekAgo));
        return new RiskAlertList(stats, STAGES, WEIGHTS, alerts);
    }

    @Transactional
    public RiskAlertDetail detail(Long alertId, String reason, Jwt jwt) {
        Employee employee = employeeResolver.require(jwt);
        if (reason == null || !VIEW_REASONS.contains(reason.trim())) {
            throw new GeneralException(LoanErrorCode.INVALID_VIEW_REASON);
        }
        Alert alert = alertRepository.findWithCompanyById(alertId)
                .orElseThrow(() -> new GeneralException(LoanMonitoringErrorCode.ALERT_NOT_FOUND));
        logRepository.save(Log.builder()
                .actionType(LogActionType.VIEW_EVALUATION)
                .outcome(LogOutcome.SUCCESS)
                .reason(reason.trim())
                .targetId(alert.getId())
                .company(alert.getCompany())
                .employee(employee)
                .build());
        List<Action> actions = actions(List.of(alert.getId())).getOrDefault(alert.getId(), List.of());
        return new RiskAlertDetail(toRiskAlert(alert, actions), STAGES, WEIGHTS);
    }

    private RiskAlert toRiskAlert(Alert alert, List<Action> actions) {
        Company company = alert.getCompany();
        List<String> lines = reasonLines(alert.getReasons());
        List<Signal> signals = lines.stream().map(EmployeeRiskAlertService::signal).toList();
        String immediate = lines.stream()
                .filter(line -> line.startsWith("이벤트") && IMMEDIATE_EVENTS.stream().anyMatch(line::contains))
                .findFirst().map(line -> POINTS.matcher(line).replaceAll("")).orElse(null);
        int score = alert.getTotalScore() == null ? 0 : alert.getTotalScore().setScale(0, RoundingMode.HALF_UP).intValue();
        return new RiskAlert(alert.getId(), company.getId(), company.getCompanyName(), tier(company.getId()),
                company.getIndustry() == null ? null : company.getIndustry().getLabel(), signals, score,
                AlertStage.of(alert.getTotalScore()).getLabel(), immediate, actions,
                propagation(company.getId(), score), alert.getCreatedAt(), alert.getEndAt());
    }

    static List<String> reasonLines(String reasons) {
        if (reasons == null || reasons.isBlank()) {
            return List.of();
        }
        return Arrays.stream(reasons.split("\\R")).map(String::trim).filter(line -> !line.isEmpty()).toList();
    }

    /** "상환 지연 12일 (+20)" → 상환 지연 신호 20점. 점수 표시가 없으면 종류별 가중치를 쓴다 */
    static Signal signal(String line) {
        if (Alert.isAiReason(line)) {
            Matcher score = AI_SCORE.matcher(line);
            int points = score.find() ? Integer.parseInt(score.group(1)) : 0;
            return new Signal("aiScore", label("aiScore"), line.trim(), points);
        }
        String kind = line.startsWith("이벤트") ? "event"
                : line.contains("상환") ? "repayDelay"
                : line.contains("지급") || line.contains("대금") ? "payDelay"
                : line.contains("납품") ? "deliveryDelay"
                : line.contains("발주") ? "orderDrop"
                : "event";
        Matcher matcher = POINTS.matcher(line);
        int points = matcher.find() ? Integer.parseInt(matcher.group(1)) : weight(kind);
        String detail = POINTS.matcher(line).replaceAll("");
        return new Signal(kind, label(kind), detail, points);
    }

    private static int weight(String kind) {
        return switch (kind) {
            case "payDelay" -> WEIGHTS.payDelay();
            case "repayDelay" -> WEIGHTS.repayDelay();
            case "orderDrop" -> WEIGHTS.orderDrop();
            case "deliveryDelay" -> WEIGHTS.deliveryDelay();
            default -> WEIGHTS.event();
        };
    }

    private static String label(String kind) {
        return switch (kind) {
            case "payDelay" -> "대금 지급 지연";
            case "repayDelay" -> "상환 지연";
            case "orderDrop" -> "발주 급감";
            case "deliveryDelay" -> "납품 지연";
            case "aiScore" -> "AI 위험 평가";
            default -> "이벤트";
        };
    }

    private static int stageOrder(String label) {
        for (AlertStage stage : AlertStage.values()) {
            if (stage.getLabel().equals(label)) {
                return stage.ordinal();
            }
        }
        return 0;
    }

    private Map<Long, List<Action>> actions(List<Long> alertIds) {
        Map<Long, List<Action>> result = new HashMap<>();
        if (alertIds.isEmpty()) {
            return result;
        }
        for (Log log : logRepository.findByActionTypeAndTargetIds(LogActionType.ALERT_ACTION, alertIds)) {
            result.computeIfAbsent(log.getTargetId(), id -> new ArrayList<>()).add(new Action(log.getReason(),
                    log.getEmployee() == null ? null : log.getEmployee().getName(), log.getCreatedAt()));
        }
        return result;
    }

    /** 몇 차 협력사인지. 납품하는 발주(supplier = 이 기업)를 따라 원청까지 올라간 단계 수 */
    private String tier(Long companyId) {
        Set<Long> level = Set.of(companyId);
        Set<Long> seen = new HashSet<>(level);
        int depth = 0;
        while (depth < 10) {
            Set<Long> buyers = new HashSet<>();
            for (Order order : orderRepository.findActiveBySuppliers(level)) {
                if (seen.add(order.getBuyerId())) {
                    buyers.add(order.getBuyerId());
                }
            }
            if (buyers.isEmpty()) {
                break;
            }
            depth++;
            level = buyers;
        }
        return depth == 0 ? "원청" : depth + "차 협력사";
    }

    /**
     * 경보 기업에서 납품받는 위쪽 기업을 단계별로 따라간다.
     * 의존도 = 그 기업의 전체 매입 중 아래 기업에서 받은 금액 비중, 위험도 = 아래 단계 위험도 × 의존도.
     */
    private List<Propagation> propagation(Long companyId, int score) {
        List<Propagation> result = new ArrayList<>();
        Map<Long, Integer> risks = new HashMap<>(Map.of(companyId, Math.min(score, 100)));
        Set<Long> seen = new HashSet<>(Set.of(companyId));
        Set<Long> level = Set.of(companyId);
        for (int distance = 1; distance <= MAX_DISTANCE && !level.isEmpty(); distance++) {
            List<Order> upward = orderRepository.findActiveBySuppliers(level);
            Map<Long, String> buyers = new HashMap<>();
            Map<Long, BigDecimal> fromBelow = new HashMap<>();
            Map<Long, Integer> riskFromBelow = new HashMap<>();
            for (Order order : upward) {
                Long buyerId = order.getBuyerId();
                if (seen.contains(buyerId)) {
                    continue;
                }
                buyers.put(buyerId, "");
                fromBelow.merge(buyerId, amount(order), BigDecimal::add);
                riskFromBelow.merge(buyerId, risks.getOrDefault(order.getSupplierId(), 0), Math::max);
            }
            if (buyers.isEmpty()) {
                break;
            }
            // 발주는 거래 DB에 있어 기업 이름과 위험평가 점수는 RDS에서 따로 읽는다
            Map<Long, GradeStatus> grades = new HashMap<>();
            companyRepository.findAllById(buyers.keySet()).forEach(company -> {
                buyers.put(company.getId(), company.getCompanyName());
                grades.put(company.getId(), AlertStage.gradeOf(company.getAlertCode()));
            });
            Map<Long, BigDecimal> purchases = new HashMap<>();
            for (Order order : orderRepository.findActiveByBuyers(buyers.keySet())) {
                purchases.merge(order.getBuyerId(), amount(order), BigDecimal::add);
            }
            Map<Long, BigDecimal> exposure = new HashMap<>();
            for (Object[] row : loanRepository.sumOutstandingByCompanies(buyers.keySet())) {
                exposure.put((Long) row[0], (BigDecimal) row[1]);
            }

            for (var entry : buyers.entrySet()) {
                Long id = entry.getKey();
                BigDecimal total = purchases.getOrDefault(id, BigDecimal.ZERO);
                int dependency = total.signum() == 0 ? 0 : fromBelow.get(id).multiply(BigDecimal.valueOf(100))
                        .divide(total, 0, RoundingMode.HALF_UP).intValue();
                int risk = Math.round(riskFromBelow.getOrDefault(id, 0) * dependency / 100f);
                risks.put(id, risk);
                result.add(new Propagation(id, entry.getValue(), distance, dependency,
                        exposure.getOrDefault(id, BigDecimal.ZERO), grades.get(id), risk));
            }
            seen.addAll(buyers.keySet());
            level = buyers.keySet();
        }
        result.sort(Comparator.comparingInt(Propagation::distance)
                .thenComparing(Comparator.comparingInt(Propagation::risk).reversed()));
        return result;
    }

    private static BigDecimal amount(Order order) {
        return order.getOrderAmount() == null ? BigDecimal.ZERO : order.getOrderAmount();
    }
}
