package wonit.chainone.backend.domain.loan.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.enums.AlertStage;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.repository.CreditLimitRepository;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.Applicable;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.Available;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.Basis;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.CorpLimit;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.Fund;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.FundGrade;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.FundLoan;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.OrderLoanStatus;
import wonit.chainone.backend.domain.loan.dto.response.CompanyFundResponses.Reason;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.exception.CompanyFundErrorCode;
import wonit.chainone.backend.domain.loan.repository.CompanyFundQueryRepository;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderNetworkRepository;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.domain.trade.repository.CreditInfoRepository;
import wonit.chainone.backend.global.exception.GeneralException;

/**
 * 기업 화면의 생산자금: 기업 한도 신청·재신청, 생산자금 신청·추가 실행, 현황 조회.
 *
 * <p>기업 한도는 기업 하나에 하나다(최대 30억). 한도 신청·재신청은 그때마다 한도 신청(limit_application)을 하나 만들어
 * 은행 심사로 보내고, 승인되면 한도(credit_limit)가 생긴다. 가장 최근에 승인된 유효한 한도가 그 기업의 한도다.
 * ERD상 한도 신청에 발주처가 필요해, 가장 최근에 받은 발주의 발주처와 그 발주를 근거로 적는다.</p>
 *
 * <p>생산자금은 받은 발주 어느 것이든 "발주금액의 80%"와 "기업 한도 잔액" 중 작은 금액까지 신청할 수 있다.
 * 한도 잔액 = 승인 한도 − 실행 중(실행·연체)인 대출 합계. 은행 여신 담당이 승인하면 실행된다.</p>
 *
 * <p>발주는 거래 DB에 있어 대출·한도 신청은 발주 ID만 들고 있다. 발주와 기업 이름은 ID로 따로 읽는다.</p>
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CompanyFundService {
    /** 기업 한도 최대 금액. 운영 설정값이 생기면 그쪽에서 받는다 */
    static final BigDecimal CORP_LIMIT_MAX = new BigDecimal("3000000000");
    /** 건별 대출 비율 (발주금액 대비 %) */
    static final int PER_ORDER_RATE = 80;
    /** 실행 전 대출의 예정 만기 = 근거 발주 납기일 + 60일 (승인할 때 계산과 같음) */
    static final long MATURITY_DAYS_AFTER_DELIVERY = 60;
    /** 등급 근거 문장 중 위험을 낮춘 항목으로 보는 표현 */
    static final List<String> GOOD_WORDS = List.of("없음", "없이", "안정", "낮음", "낮고", "이어");
    static final List<String> LOAN_OPEN_ORDER_STATUSES = List.of("ACCEPTED", "DELIVERED");
    static final List<String> INCREASE_OPEN_ORDER_STATUSES = List.of("ACCEPTED", "DELIVERED", "RECEIVED");
    static final Set<LimitApplicationStatus> IN_PROGRESS = EnumSet.of(LimitApplicationStatus.SUBMITTED,
            LimitApplicationStatus.REVIEWING, LimitApplicationStatus.PENDING_GUARANTEE);

    private final CompanyFundQueryRepository fundRepository;
    private final CompanyRepository companyRepository;
    private final CreditInfoRepository creditInfoRepository;
    private final CreditLimitRepository creditLimitRepository;
    private final GradeRepository gradeRepository;
    private final LimitApplicationRepository applicationRepository;
    private final LoanRepository loanRepository;
    private final OrderRepository orderRepository;
    private final OrderNetworkRepository orderNetworkRepository;

    // ---------- 조회 ----------

    public Fund fund(Long companyId) {
        Context context = context(companyId);
        List<Order> received = orderNetworkRepository.findActiveBySuppliers(List.of(companyId));
        Set<Long> loanOrderIds = new java.util.HashSet<>();
        context.loans.forEach(loan -> loanOrderIds.add(loan.getOrderId()));
        Map<Long, String> names = companyNames(received.stream().map(Order::getBuyerId).toList());

        List<Applicable> applicable = received.stream()
                .filter(order -> LOAN_OPEN_ORDER_STATUSES.contains(order.getOrderStatus()))
                .filter(order -> !loanOrderIds.contains(order.getId()))
                .sorted(Comparator.comparing(Order::getId).reversed())
                .map(order -> {
                    Available available = available(order, context);
                    String blocked = available == null ? "기업 한도가 아직 승인되지 않았습니다."
                            : available.amount().signum() <= 0 ? "기업 한도를 모두 사용했습니다." : null;
                    return new Applicable(order.getId(), order.getOrderNumber(), order.getItemName(),
                            names.get(order.getBuyerId()), order.getOrderAmount(), order.getOrderStatus(),
                            available == null ? null : available.amount(), blocked);
                })
                .toList();
        Map<Long, LocalDateTime> repaidAt = repaidAt(context.loans);
        Map<Long, String> loanNames = companyNames(context.orders.values().stream().map(Order::getBuyerId).toList());
        List<FundLoan> loans = context.loans.stream().map(loan -> fundLoan(loan, context, repaidAt, loanNames)).toList();
        return new Fund(corpLimit(companyId, context), grade(companyId), applicable, loans);
    }

    public OrderLoanStatus orderLoan(Long companyId, Long orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new GeneralException(CompanyFundErrorCode.ORDER_NOT_FOUND));
        if (!order.getSupplierId().equals(companyId)) {
            if (!order.getBuyerId().equals(companyId)) {
                throw new GeneralException(CompanyFundErrorCode.ORDER_NOT_FOUND);
            }
            return new OrderLoanStatus(null, null);
        }
        Context context = context(companyId);
        Optional<Loan> loan = context.loans.stream()
                .filter(item -> item.getOrderId().equals(orderId)).findFirst();
        if (loan.isPresent()) {
            return new OrderLoanStatus(fundLoan(loan.get(), context, repaidAt(List.of(loan.get())),
                    companyNames(List.of(order.getBuyerId()))), null);
        }
        Available available = LOAN_OPEN_ORDER_STATUSES.contains(order.getOrderStatus()) ? available(order, context) : null;
        return new OrderLoanStatus(null, available);
    }

    // ---------- 기업 한도 신청 ----------

    @Transactional
    public CorpLimit apply(Long companyId) {
        Context context = context(companyId);
        if (!"NONE".equals(corpStatus(context))) {
            throw new GeneralException(CompanyFundErrorCode.LIMIT_ALREADY_APPLIED);
        }
        submitApplications(companyId, context);
        return corpLimit(companyId, context(companyId));
    }

    @Transactional
    public CorpLimit reapply(Long companyId) {
        Context context = context(companyId);
        if (!"APPROVED".equals(corpStatus(context))) {
            throw new GeneralException(CompanyFundErrorCode.LIMIT_NOT_APPROVED);
        }
        submitApplications(companyId, context);
        return corpLimit(companyId, context(companyId));
    }

    /**
     * 기업 한도 신청을 하나 만든다. ERD상 발주처가 필요해 가장 최근에 받은 발주의 발주처와 그 발주를 근거로 적는다.
     * 신용정보가 아직 없는 신규 기업도 받는다(은행 심사 화면에 자료 없음으로 보인다).
     */
    private void submitApplications(Long companyId, Context context) {
        Company supplier = companyRepository.findById(companyId)
                .orElseThrow(() -> new GeneralException(CompanyFundErrorCode.COMPANY_NOT_FOUND));
        Account account = fundRepository.findAccounts(companyId).stream().findFirst()
                .orElseThrow(() -> new GeneralException(CompanyFundErrorCode.ACCOUNT_MISSING));
        CreditInfo creditInfo = creditInfoRepository.findTopByCompanyIdOrderByIdDesc(companyId).orElse(null);
        Order basis = orderNetworkRepository.findActiveBySuppliers(List.of(companyId)).stream()
                .max(Comparator.comparing(Order::getId))
                .orElseThrow(() -> new GeneralException(CompanyFundErrorCode.NO_RECEIVED_ORDERS));
        Company buyer = companyRepository.findById(basis.getBuyerId())
                .orElseThrow(() -> new GeneralException(CompanyFundErrorCode.COMPANY_NOT_FOUND));
        applicationRepository.saveAndFlush(LimitApplication.builder()
                .supplierCompany(supplier)
                .buyerCompany(buyer)
                .status(LimitApplicationStatus.SUBMITTED)
                .account(account)
                .creditInfo(creditInfo)
                .basisOrder(basis)
                .build());
    }

    // ---------- 생산자금 신청·추가 실행 ----------

    @Transactional
    public OrderLoanStatus requestLoan(Long companyId, Long orderId, BigDecimal amount) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new GeneralException(CompanyFundErrorCode.ORDER_NOT_FOUND));
        if (!order.getSupplierId().equals(companyId)) {
            throw new GeneralException(CompanyFundErrorCode.ORDER_NOT_FOUND);
        }
        Context context = context(companyId);
        boolean hasLoan = context.loans.stream().anyMatch(loan -> loan.getOrderId().equals(orderId));
        if (hasLoan || !LOAN_OPEN_ORDER_STATUSES.contains(order.getOrderStatus())) {
            throw new GeneralException(CompanyFundErrorCode.LOAN_NOT_ELIGIBLE);
        }
        CreditLimit limit = Optional.ofNullable(context.current())
                .orElseThrow(() -> new GeneralException(CompanyFundErrorCode.LOAN_NOT_ELIGIBLE));
        Available available = available(order, context);
        if (amount == null || amount.signum() <= 0 || available == null || amount.compareTo(available.amount()) > 0) {
            throw new GeneralException(CompanyFundErrorCode.INVALID_LOAN_AMOUNT);
        }
        loanRepository.saveAndFlush(Loan.builder()
                .loanAmount(amount)
                .order(order)
                .creditLimit(limit)
                .status(LoanStatus.REQUESTED)
                .reviewStatus(LoanReviewStatus.PENDING)
                .build());
        return orderLoan(companyId, orderId);
    }

    @Transactional
    public OrderLoanStatus increaseLoan(Long companyId, Long loanId, BigDecimal amount) {
        Loan loan = loanRepository.findForApproval(loanId)
                .orElseThrow(() -> new GeneralException(CompanyFundErrorCode.LOAN_NOT_FOUND));
        Order order = orderRepository.findById(loan.getOrderId())
                .orElseThrow(() -> new GeneralException(CompanyFundErrorCode.LOAN_NOT_FOUND));
        if (!order.getSupplierId().equals(companyId)) {
            throw new GeneralException(CompanyFundErrorCode.LOAN_NOT_FOUND);
        }
        Context context = context(companyId);
        if (!canIncrease(loan, context)) {
            throw new GeneralException(CompanyFundErrorCode.LOAN_NOT_INCREASABLE);
        }
        BigDecimal rest = maxAmount(loan, context).subtract(loan.getLoanAmount());
        if (amount == null || amount.signum() <= 0 || amount.compareTo(rest) > 0) {
            throw new GeneralException(CompanyFundErrorCode.INVALID_LOAN_AMOUNT);
        }
        // 한도별 사용액은 기록용이다. 기업 한도 잔액은 위에서 확인했고, 지금 기업 한도에 더한다.
        context.current().reserve(amount);
        loan.increase(amount);
        loanRepository.flush();
        return orderLoan(companyId, order.getId());
    }

    // ---------- 계산 ----------

    /**
     * @param current 지금 쓰는 기업 한도 (가장 최근에 승인된 유효한 한도, 없으면 null)
     * @param outstanding 실행 중(실행·연체)인 대출 합계 = 기업 한도 사용액
     * @param orders 대출의 발주 (발주 ID → 발주, 거래 DB에서 읽음)
     */
    private record Context(List<LimitApplication> applications, Map<Long, CreditLimit> limitsByApplication,
                           List<Loan> loans, CreditLimit current, BigDecimal outstanding, Map<Long, Order> orders) {
        Order order(Loan loan) {
            return orders.get(loan.getOrderId());
        }

        BigDecimal remaining() {
            return current == null ? BigDecimal.ZERO
                    : current.getApprovedAmount().subtract(outstanding).max(BigDecimal.ZERO);
        }
    }

    static final Set<LoanStatus> OUTSTANDING = EnumSet.of(LoanStatus.EXECUTED, LoanStatus.OVERDUE);

    private Context context(Long companyId) {
        List<LimitApplication> applications = fundRepository.findApplications(companyId);
        Map<Long, CreditLimit> limits = new HashMap<>();
        if (!applications.isEmpty()) {
            creditLimitRepository.findByLimitApplicationIdIn(applications.stream().map(LimitApplication::getId).toList())
                    .forEach(limit -> limits.put(limit.getLimitApplication().getId(), limit));
        }
        LocalDate today = LocalDate.now();
        CreditLimit current = applications.stream()
                .filter(application -> application.getStatus() == LimitApplicationStatus.APPROVED)
                .map(application -> limits.get(application.getId()))
                .filter(limit -> limit != null && isActive(limit, today))
                .max(Comparator.comparing(limit -> limit.getLimitApplication().getId()))
                .orElse(null);
        List<Loan> loans = fundRepository.findLoans(companyId);
        BigDecimal outstanding = loans.stream().filter(loan -> OUTSTANDING.contains(loan.getStatus()))
                .map(Loan::getLoanAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<Long, Order> orders = loans.isEmpty() ? Map.of()
                : orderRepository.findAllById(loans.stream().map(Loan::getOrderId).distinct().toList()).stream()
                .collect(Collectors.toMap(Order::getId, Function.identity()));
        return new Context(applications, limits, loans, current, outstanding, orders);
    }

    private static boolean isActive(CreditLimit limit, LocalDate today) {
        return !today.isBefore(limit.getStartDate()) && !today.isAfter(limit.getEndDate());
    }

    private static BigDecimal perOrderCap(Order order) {
        BigDecimal orderAmount = order.getOrderAmount() == null ? BigDecimal.ZERO : order.getOrderAmount();
        return orderAmount.multiply(BigDecimal.valueOf(PER_ORDER_RATE)).divide(BigDecimal.valueOf(100), 0, RoundingMode.DOWN);
    }

    /** 새로 신청할 수 있는 금액 = 발주금액 80%와 기업 한도 잔액 중 작은 금액. 기업 한도가 없으면 null */
    private static Available available(Order order, Context context) {
        if (context.current() == null) {
            return null;
        }
        BigDecimal cap = perOrderCap(order);
        BigDecimal remaining = context.remaining();
        return remaining.compareTo(cap) < 0
                ? new Available(remaining, "발주금액의 80%와 기업 한도 잔액 중 작은 금액")
                : new Available(cap, "발주금액의 80%");
    }

    /** 이 대출로 빌릴 수 있는 최대 금액 = 발주금액 80%와 (지금 대출 + 기업 한도 잔액) 중 작은 금액 */
    private static BigDecimal maxAmount(Loan loan, Context context) {
        BigDecimal remaining = context.remaining();
        BigDecimal reachable = loan.getStatus() == LoanStatus.EXECUTED
                ? loan.getLoanAmount().add(remaining) : loan.getLoanAmount().max(remaining);
        return perOrderCap(context.order(loan)).min(reachable);
    }

    private static boolean canIncrease(Loan loan, Context context) {
        return loan.getStatus() == LoanStatus.EXECUTED
                && context.current() != null
                && INCREASE_OPEN_ORDER_STATUSES.contains(context.order(loan).getOrderStatus())
                && loan.getLoanAmount().compareTo(maxAmount(loan, context)) < 0;
    }

    private Map<Long, LocalDateTime> repaidAt(List<Loan> loans) {
        Map<Long, LocalDateTime> result = new HashMap<>();
        List<Long> repaid = loans.stream().filter(loan -> loan.getStatus() == LoanStatus.REPAID).map(Loan::getId).toList();
        if (!repaid.isEmpty()) {
            for (Object[] row : fundRepository.findLastRepaidAt(repaid)) {
                result.put((Long) row[0], (LocalDateTime) row[1]);
            }
        }
        return result;
    }

    private static FundLoan fundLoan(Loan loan, Context context, Map<Long, LocalDateTime> repaidAt,
                                     Map<Long, String> names) {
        Order order = context.order(loan);
        LocalDate dueDate = loan.getLoanExpirationDate() != null ? loan.getLoanExpirationDate()
                : order.getDeliveryDueDate() == null ? null
                : order.getDeliveryDueDate().plusDays(MATURITY_DAYS_AFTER_DELIVERY);
        return new FundLoan(loan.getId(), loan.getLoanAmount(), loan.getStatus(), loan.getLoanExecutionDate(), dueDate,
                repaidAt.get(loan.getId()), order.getId(), order.getOrderNumber(), order.getItemName(),
                names.get(order.getBuyerId()), loan.getCreatedAt(), maxAmount(loan, context),
                canIncrease(loan, context));
    }

    /** 기업 ID → 기업명 (발주는 거래 DB에 있어 기업 이름을 따로 읽는다) */
    private Map<Long, String> companyNames(List<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new HashMap<>();
        companyRepository.findAllById(ids.stream().distinct().toList())
                .forEach(company -> names.put(company.getId(), company.getCompanyName()));
        return names;
    }

    /** NONE · REVIEWING · APPROVED · REAPPLYING */
    private static String corpStatus(Context context) {
        LocalDate today = LocalDate.now();
        boolean approved = context.applications.stream().anyMatch(application ->
                application.getStatus() == LimitApplicationStatus.APPROVED
                        && context.limitsByApplication.containsKey(application.getId())
                        && isActive(context.limitsByApplication.get(application.getId()), today));
        boolean inProgress = context.applications.stream()
                .anyMatch(application -> IN_PROGRESS.contains(application.getStatus()));
        if (approved) {
            return inProgress ? "REAPPLYING" : "APPROVED";
        }
        return inProgress ? "REVIEWING" : "NONE";
    }

    private CorpLimit corpLimit(Long companyId, Context context) {
        String status = corpStatus(context);
        if ("NONE".equals(status)) {
            return new CorpLimit(status, null, null, CORP_LIMIT_MAX, null, null, null, null, null, null);
        }
        CreditLimit current = context.current();
        LimitApplication latestInProgress = context.applications.stream()
                .filter(application -> IN_PROGRESS.contains(application.getStatus()))
                .max(Comparator.comparing(LimitApplication::getId)).orElse(null);
        // 승인된 한도가 있으면 그 신청, 없으면 심사 중인 신청을 대표로 보여 준다
        LimitApplication shown = current != null ? current.getLimitApplication() : latestInProgress;
        LocalDate approvedAt = current == null ? null
                : Optional.ofNullable(current.getLimitApplication().getUpdatedAt()).map(LocalDateTime::toLocalDate)
                .orElse(current.getStartDate());
        LocalDate reappliedAt = "REAPPLYING".equals(status) && latestInProgress != null
                ? latestInProgress.getCreatedAt().toLocalDate() : null;
        FundGrade grade = current != null ? grade(companyId) : null;
        return new CorpLimit(status, shown.getApplicationNumber(), shown.getCreatedAt().toLocalDate(), CORP_LIMIT_MAX,
                current == null ? null : current.getApprovedAmount(), current == null ? null : context.outstanding(),
                grade == null ? null : grade.score(), approvedAt, reappliedAt, basis(companyId));
    }

    private Basis basis(Long companyId) {
        List<Order> received = orderNetworkRepository.findActiveBySuppliers(List.of(companyId));
        BigDecimal amount = received.stream().map(Order::getOrderAmount).filter(value -> value != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Basis(received.size(), amount, LocalDate.now());
    }

    /**
     * 신용위험 평가. 점수와 등급은 AI 위험평가 점수(company.alert_code)로 정한다(안정 0~39 · 주의 40~69 · 위험 70~100).
     * 아직 평가 전(alert_code가 null)이면 null이다.
     * 추정 부실확률과 판정 근거는 최근 등급 기록에서 가져오고, 기록이 없으면 0과 빈 목록이다.
     * 판정 근거는 explanation을 줄(또는 쉼표)마다 나눠 쓴다. "good:" / "warn:" 머리말이 있으면 그대로 따르고,
     * 없으면 위험을 낮추는 표현(없음·안정·낮음 등)이 들어간 줄을 good, 나머지를 warn으로 본다.
     */
    private FundGrade grade(Long companyId) {
        Integer score = companyRepository.findById(companyId).map(Company::getAlertCode).orElse(null);
        if (score == null) {
            return null;
        }
        Grade grade = gradeRepository.findLatestByCompanyIds(List.of(companyId)).stream().findFirst().orElse(null);
        BigDecimal pd = grade == null || grade.getDefaultProbability() == null ? BigDecimal.ZERO
                : grade.getDefaultProbability().setScale(1, RoundingMode.HALF_UP);
        List<Reason> reasons = new ArrayList<>();
        String explanation = grade == null ? null : grade.getExplanation();
        if (explanation != null) {
            for (String line : explanation.split("\\R|,")) {
                String text = line.trim();
                if (text.isEmpty()) {
                    continue;
                }
                if (text.startsWith("good:")) {
                    reasons.add(new Reason(text.substring(5).trim(), "good"));
                } else if (text.startsWith("warn:")) {
                    reasons.add(new Reason(text.substring(5).trim(), "warn"));
                } else {
                    reasons.add(new Reason(text, GOOD_WORDS.stream().anyMatch(text::contains) ? "good" : "warn"));
                }
            }
        }
        return new FundGrade(AlertStage.gradeOf(score), pd, score, reasons);
    }
}
