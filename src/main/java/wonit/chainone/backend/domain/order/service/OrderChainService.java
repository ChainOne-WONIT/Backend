package wonit.chainone.backend.domain.order.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.AlertStage;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.employee.service.CurrentEmployeeProvider;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.repository.LoanQueryRepository;
import wonit.chainone.backend.domain.order.dto.response.OrderChainResponse;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderChainRepository;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;

/**
 * 수락된 발주를 parent_order_id로 이어 발주 체인을 만든다.
 * 맨 위 발주(부모가 없거나 부모가 수락되지 않은 발주)부터 끝 발주까지의 갈래마다 체인 하나를 만든다.
 */
@Service
@Transactional(readOnly = true, transactionManager = "tradeTransactionManager")
@RequiredArgsConstructor
public class OrderChainService {
    static final String ROOT_TIER = "시작 기업";
    private static final Set<LoanStatus> BALANCE_STATUSES = Set.of(LoanStatus.EXECUTED, LoanStatus.OVERDUE);

    private final OrderChainRepository orderChainRepository;
    private final LoanQueryRepository loanQueryRepository;
    private final AlertRepository alertRepository;
    private final CompanyRepository companyRepository;
    private final CurrentEmployeeProvider currentEmployeeProvider;

    public List<OrderChainResponse> chains(List<String> companyNames, String tier, Jwt jwt) {
        currentEmployeeProvider.require(jwt);
        Integer tierDepth = parseTier(tier);
        Set<String> names = companyNames == null ? Set.of() : companyNames.stream()
                .filter(Objects::nonNull).map(String::trim).filter(name -> !name.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));

        List<Order> orders = orderChainRepository.findAccepted();
        Map<Long, Company> companies = companies(orders);
        List<List<Order>> paths = paths(orders).stream()
                .filter(path -> matches(nodeCompanies(path, companies), names, tierDepth))
                .toList();
        if (paths.isEmpty()) {
            return List.of();
        }

        Set<Long> orderIds = paths.stream().flatMap(List::stream).map(Order::getId).collect(Collectors.toSet());
        Map<Long, List<Loan>> loansByOrder = loanQueryRepository.findByOrderIds(orderIds).stream()
                .collect(Collectors.groupingBy(Loan::getOrderId));
        Map<Long, BigDecimal> repaid = repaidPrincipal(loansByOrder);
        Map<Long, AlertStage> stages = alertStages(paths, companies);

        return paths.stream()
                .map(path -> toResponse(path, companies, loansByOrder, repaid, stages))
                .toList();
    }

    private Integer parseTier(String tier) {
        if (tier == null || tier.isBlank()) {
            return null;
        }
        String value = tier.trim();
        if (!value.matches("[1-9]차")) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER, "tier는 1차·2차·3차 형식이어야 합니다.");
        }
        return value.charAt(0) - '0';
    }

    private List<List<Order>> paths(List<Order> orders) {
        Map<Long, Order> byId = new HashMap<>();
        orders.forEach(order -> byId.put(order.getId(), order));
        Map<Long, List<Order>> children = new HashMap<>();
        List<Order> roots = new ArrayList<>();
        for (Order order : orders) {
            Order parent = order.getParentOrder();
            if (parent == null || !byId.containsKey(parent.getId()) || parent.getId().equals(order.getId())) {
                roots.add(order);
            } else {
                children.computeIfAbsent(parent.getId(), id -> new ArrayList<>()).add(order);
            }
        }
        children.values().forEach(list -> list.sort(Comparator.comparing(Order::getId)));

        // 발주마다 부모가 하나뿐이라 맨 위 발주에서 내려가면 순환이 생기지 않는다
        List<List<Order>> result = new ArrayList<>();
        for (Order root : roots) {
            collect(root, children, new ArrayDeque<>(), result);
        }
        return result;
    }

    private void collect(Order order, Map<Long, List<Order>> children, Deque<Order> path,
                         List<List<Order>> result) {
        path.addLast(order);
        List<Order> next = children.getOrDefault(order.getId(), List.of());
        if (next.isEmpty()) {
            result.add(new ArrayList<>(path));
        } else {
            for (Order child : next) {
                collect(child, children, path, result);
            }
        }
        path.removeLast();
    }

    // 노드 위치: 0 = 시작 기업(맨 위 발주의 발주 기업), n = n차(n번째 발주의 공급 기업)
    private List<Company> nodeCompanies(List<Order> path, Map<Long, Company> companyById) {
        List<Company> companies = new ArrayList<>();
        companies.add(company(path.getFirst().getBuyerId(), companyById));
        path.forEach(order -> companies.add(company(order.getSupplierId(), companyById)));
        return companies;
    }

    private boolean matches(List<Company> companies, Set<String> names, Integer tierDepth) {
        for (String name : names) {
            boolean found = companies.stream().anyMatch(company -> name.equals(company.getCompanyName()));
            if (!found) {
                return false;
            }
        }
        if (tierDepth == null) {
            return true;
        }
        if (tierDepth >= companies.size()) {
            return false;
        }
        return names.isEmpty() || names.contains(companies.get(tierDepth).getCompanyName());
    }

    private Map<Long, BigDecimal> repaidPrincipal(Map<Long, List<Loan>> loansByOrder) {
        Set<Long> loanIds = loansByOrder.values().stream().flatMap(List::stream)
                .filter(loan -> BALANCE_STATUSES.contains(loan.getStatus()))
                .map(Loan::getId).collect(Collectors.toSet());
        if (loanIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, BigDecimal> repaid = new HashMap<>();
        for (Object[] row : loanQueryRepository.sumRepaidPrincipalByLoanIds(loanIds)) {
            repaid.put((Long) row[0], (BigDecimal) row[1]);
        }
        return repaid;
    }

    private Map<Long, AlertStage> alertStages(List<List<Order>> paths, Map<Long, Company> companyById) {
        Set<Long> companyIds = paths.stream().flatMap(path -> nodeCompanies(path, companyById).stream())
                .map(Company::getId).collect(Collectors.toSet());
        Map<Long, AlertStage> stages = new HashMap<>();
        for (Alert alert : alertRepository.findActiveByCompanyIds(companyIds, LocalDateTime.now())) {
            AlertStage stage = AlertStage.of(alert.getTotalScore());
            stages.merge(alert.getCompany().getId(), stage,
                    (first, second) -> first.compareTo(second) >= 0 ? first : second);
        }
        return stages;
    }

    private OrderChainResponse toResponse(List<Order> path, Map<Long, Company> companyById,
                                          Map<Long, List<Loan>> loansByOrder,
                                          Map<Long, BigDecimal> repaid, Map<Long, AlertStage> stages) {
        List<Company> companies = nodeCompanies(path, companyById);
        List<OrderChainResponse.Node> nodes = new ArrayList<>();
        for (int i = 0; i < companies.size(); i++) {
            Company company = companies.get(i);
            nodes.add(new OrderChainResponse.Node(company.getId(), company.getCompanyName(),
                    i == 0 ? ROOT_TIER : i + "차",
                    stages.getOrDefault(company.getId(), AlertStage.STABLE).getLabel()));
        }

        BigDecimal loanBalance = BigDecimal.ZERO;
        List<OrderChainResponse.ChainOrder> chainOrders = new ArrayList<>();
        for (Order order : path) {
            List<Loan> loans = loansByOrder.getOrDefault(order.getId(), List.of());
            for (Loan loan : loans) {
                if (BALANCE_STATUSES.contains(loan.getStatus())) {
                    loanBalance = loanBalance.add(loan.getLoanAmount()
                            .subtract(repaid.getOrDefault(loan.getId(), BigDecimal.ZERO)));
                }
            }
            OrderChainResponse.ChainLoan chainLoan = loans.stream()
                    .max(Comparator.comparing(Loan::getId))
                    .map(loan -> new OrderChainResponse.ChainLoan(loan.getId(), loan.getLoanAmount(), loan.getStatus()))
                    .orElse(null);
            chainOrders.add(new OrderChainResponse.ChainOrder(order.getId(), order.getOrderNumber(),
                    company(order.getBuyerId(), companyById).getCompanyName(),
                    company(order.getSupplierId(), companyById).getCompanyName(),
                    order.getOrderAmount(), order.getOrderStatus(), chainLoan));
        }

        Order root = path.getFirst();
        return new OrderChainResponse(root.getId(), company(root.getBuyerId(), companyById).getCompanyName(),
                root.getOrderAmount(), loanBalance, nodes, chainOrders);
    }

    // 회사는 RDS에 있으므로 체인에 나오는 회사를 한 번에 조회한다
    private Map<Long, Company> companies(List<Order> orders) {
        Set<Long> ids = new HashSet<>();
        orders.forEach(order -> {
            ids.add(order.getBuyerId());
            ids.add(order.getSupplierId());
        });
        if (ids.isEmpty()) {
            return Map.of();
        }
        return companyRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Company::getId, Function.identity()));
    }

    private Company company(Long id, Map<Long, Company> companyById) {
        Company company = companyById.get(id);
        if (company == null) {
            throw new IllegalStateException("Order company does not exist: " + id);
        }
        return company;
    }
}
