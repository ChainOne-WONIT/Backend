package wonit.chainone.backend.domain.company.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.dto.response.CompanyAlertResponse;
import wonit.chainone.backend.domain.company.dto.response.CompanyAlertResponse.AlertItem;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.enums.AlertStage;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderCounterpartyRepository;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.repository.CompanyTermRepository;

/**
 * 직접 거래하는 상대(나와 발주를 주고받은 기업)에게 생긴 경보를 조회한다.
 * 그 너머의 기업과 상대의 등급은 내려주지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CompanyAlertService {
    /** 해제된 경보를 보여주는 기간. 명세에서 정해지지 않아 우선 30일로 둔다. */
    static final int RESOLVED_DAYS = 30;
    /** 거래 관계로 보지 않는 발주 상태 */
    static final List<String> EXCLUDED_ORDER_STATUSES = List.of("CANCELED", "REJECTED");
    /** 나에게 미치는 영향에 넣는 진행 중인 발주 상태 */
    static final List<String> IN_PROGRESS_ORDER_STATUSES = List.of("ACCEPTED", "DELIVERED", "RECEIVED", "PAID");

    static final String FINANCIAL_INFO = "FINANCIAL_INFO";
    static final String CREDIT_INFO = "CREDIT_INFO";

    private final OrderCounterpartyRepository orderRepository;
    private final AlertRepository alertRepository;
    private final CompanyTermRepository companyTermRepository;

    public CompanyAlertResponse alerts(Long companyId) {
        return alerts(companyId, LocalDateTime.now());
    }

    CompanyAlertResponse alerts(Long companyId, LocalDateTime now) {
        List<Long> counterpartyIds = orderRepository.findCounterpartyIds(companyId, EXCLUDED_ORDER_STATUSES)
                .stream().filter(id -> !id.equals(companyId)).toList();
        if (counterpartyIds.isEmpty()) {
            return new CompanyAlertResponse(List.of(), List.of());
        }

        List<Alert> current = alertRepository.findCurrentByCompanies(counterpartyIds, now);
        List<Alert> resolved = alertRepository.findResolvedByCompanies(counterpartyIds,
                now.minusDays(RESOLVED_DAYS), now);
        Map<Long, Set<String>> consents = consentTypes(counterpartyIds);
        Map<Long, List<Order>> ordersInProgress = current.isEmpty() ? Map.of()
                : ordersInProgress(companyId, counterpartyIds);

        return new CompanyAlertResponse(
                current.stream().map(alert -> item(alert, consents,
                        impact(ordersInProgress.get(alert.getCompany().getId())))).toList(),
                resolved.stream().map(alert -> item(alert, consents, null)).toList());
    }

    private AlertItem item(Alert alert, Map<Long, Set<String>> consents, String impact) {
        Set<String> agreed = consents.getOrDefault(alert.getCompany().getId(), Set.of());
        return new AlertItem(alert.getId(), alert.getCompany().getCompanyName(),
                AlertStage.of(alert.getTotalScore()).getLabel(), visibleReasons(alert.getReasons(), agreed),
                impact, alert.getEndAt());
    }

    /**
     * alert.reasons는 근거를 줄바꿈으로 이어 붙인 문자열이다.
     * 상환 지연은 금융거래정보 제공, 이벤트는 신용정보 제공에 상대가 동의한 경우만 보여준다.
     * AI 위험 평가 점수는 등급과 같아 본인과 은행만 보므로 거래 상대에게는 보여주지 않는다.
     */
    static List<String> visibleReasons(String reasons, Set<String> agreedConsents) {
        if (reasons == null || reasons.isBlank()) {
            return List.of();
        }
        return Arrays.stream(reasons.split("\\R"))
                .map(String::trim)
                .filter(reason -> !reason.isEmpty())
                .filter(reason -> !Alert.isAiReason(reason))
                .filter(reason -> {
                    String required = requiredConsent(reason);
                    return required == null || agreedConsents.contains(required);
                })
                .toList();
    }

    private static String requiredConsent(String reason) {
        if (reason.startsWith("이벤트")) {
            return CREDIT_INFO;
        }
        if (reason.contains("상환")) {
            return FINANCIAL_INFO;
        }
        return null;
    }

    private Map<Long, Set<String>> consentTypes(List<Long> companyIds) {
        Map<Long, Set<String>> result = new HashMap<>();
        for (CompanyTerm consent : companyTermRepository.findAgreedByCompanies(companyIds)) {
            String type = consentType(consent.getTerm());
            if (type != null) {
                result.computeIfAbsent(consent.getCompany().getId(), id -> new HashSet<>()).add(type);
            }
        }
        return result;
    }

    // 약관 종류 코드가 우선이고, 코드가 없는 기존 데이터는 약관 제목으로 구분한다.
    private static String consentType(Term term) {
        String type = term.getTermType();
        if (FINANCIAL_INFO.equals(type) || CREDIT_INFO.equals(type)) {
            return type;
        }
        String title = term.getTermTitle();
        if (title == null) {
            return null;
        }
        if (title.startsWith("금융거래정보 제공")) {
            return FINANCIAL_INFO;
        }
        if (title.startsWith("신용정보 제공")) {
            return CREDIT_INFO;
        }
        return null;
    }

    private Map<Long, List<Order>> ordersInProgress(Long companyId, List<Long> counterpartyIds) {
        Map<Long, List<Order>> result = new HashMap<>();
        for (Order order : orderRepository.findWithCounterparties(companyId, counterpartyIds,
                IN_PROGRESS_ORDER_STATUSES)) {
            Long counterpartyId = order.getBuyerId().equals(companyId)
                    ? order.getSupplierId() : order.getBuyerId();
            result.computeIfAbsent(counterpartyId, id -> new ArrayList<>()).add(order);
        }
        return result;
    }

    private static String impact(List<Order> orders) {
        if (orders == null || orders.isEmpty()) {
            return null;
        }
        BigDecimal total = orders.stream().map(Order::getOrderAmount)
                .filter(amount -> amount != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return "진행 중인 발주 " + orders.size() + "건 " + formatWon(total);
    }

    /** 720000000 → "7억 2,000만 원" */
    public static String formatWon(BigDecimal amount) {
        long won = amount.setScale(0, RoundingMode.DOWN).longValueExact();
        long eok = won / 100_000_000L;
        long man = won % 100_000_000L / 10_000L;
        long rest = won % 10_000L;
        DecimalFormat format = new DecimalFormat("#,###");
        List<String> parts = new ArrayList<>();
        if (eok > 0) {
            parts.add(format.format(eok) + "억");
        }
        if (man > 0) {
            parts.add(format.format(man) + "만");
        }
        if (rest > 0 || parts.isEmpty()) {
            parts.add(format.format(rest));
        }
        return String.join(" ", parts) + " 원";
    }
}
