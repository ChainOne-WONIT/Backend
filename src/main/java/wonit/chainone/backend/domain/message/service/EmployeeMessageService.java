package wonit.chainone.backend.domain.message.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.enums.AlertStage;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.service.CurrentEmployeeProvider;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.repository.LoanQueryRepository;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.domain.log.repository.MessageLogRepository;
import wonit.chainone.backend.domain.message.dto.response.EmployeeMessageResponse;
import wonit.chainone.backend.domain.message.exception.MessageErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;

/**
 * 알림은 테이블에 저장하지 않고 조회할 때 만든다. 로그인한 직원 역할에 맞는 알림만 돌려준다.
 * - 심사: 한도 신청 심사 대기·신보 결과 입력 대기
 * - 여신: 리스크 경보, 대출 승인 대기, 대출 상환 지연
 * - 운영: 기업 가입 승인 대기
 * 처리할 일이 있는 알림(심사·승인·경보·가입)은 그 건을 처리하면 빠진다.
 * 확인용 알림(상환 지연)은 읽음 처리하면 빠진다. 읽음은 log(READ_MESSAGE, reason = 알림 ID)에 남긴다.
 * 공지 알림은 공지가 프론트에 고정되어 있어 프론트가 만든다.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class EmployeeMessageService {
    static final String REVIEW = "review";
    static final String LOAN = "loan";
    static final String ALERT = "alert";
    static final String OVERDUE = "overdue";
    static final String NOTICE = "notice";
    static final String SIGNUP = "signup";

    private static final int SOURCE_LIMIT = 50;
    private static final Pattern MESSAGE_ID = Pattern.compile("^([a-z]+)-([1-9][0-9]{0,18})$");
    private static final Set<String> ACTION_SOURCES = Set.of(REVIEW, LOAN, ALERT, SIGNUP);
    private static final List<LimitApplicationStatus> REVIEW_WAITING = List.of(
            LimitApplicationStatus.SUBMITTED, LimitApplicationStatus.REVIEWING,
            LimitApplicationStatus.PENDING_GUARANTEE);

    private final LimitApplicationRepository limitApplicationRepository;
    private final LoanQueryRepository loanQueryRepository;
    private final AlertRepository alertRepository;
    private final MessageLogRepository messageLogRepository;
    private final LogRepository logRepository;
    private final CurrentEmployeeProvider currentEmployeeProvider;
    private final OrderRepository orderRepository;
    private final CompanyRepository companyRepository;

    public List<EmployeeMessageResponse> messages(Jwt jwt) {
        Employee employee = currentEmployeeProvider.require(jwt);
        Pageable limit = PageRequest.of(0, SOURCE_LIMIT);
        List<EmployeeMessageResponse> messages = switch (ViewRole.of(employee)) {
            case REVIEW -> reviewMessages(limit);
            case LOAN -> loanMessages(employee, limit);
            case OPS -> signupMessages(limit);
        };
        messages.sort(Comparator.comparing(EmployeeMessageResponse::createdAt,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return messages;
    }

    private List<EmployeeMessageResponse> reviewMessages(Pageable limit) {
        List<EmployeeMessageResponse> messages = new ArrayList<>();
        for (LimitApplication application : limitApplicationRepository.findPendingPreview(
                REVIEW_WAITING, null, null, null, limit)) {
            boolean guarantee = application.getStatus() == LimitApplicationStatus.PENDING_GUARANTEE;
            messages.add(new EmployeeMessageResponse(
                    REVIEW + "-" + application.getId(), application.getCreatedAt(),
                    guarantee ? "신보 결과 입력" : "심사 대기", false,
                    application.getApplicationNumber() + " " + application.getSupplierCompany().getCompanyName(),
                    guarantee ? "한도 신청 · 신보 승인 결과 입력 대기" : "한도 신청 심사 대기",
                    "/bank/review/applications/" + application.getId(), false));
        }
        return messages;
    }

    private List<EmployeeMessageResponse> loanMessages(Employee employee, Pageable limit) {
        Set<String> read = new HashSet<>(messageLogRepository.findReadMessageIds(employee.getId()));
        List<EmployeeMessageResponse> messages = new ArrayList<>();
        for (Alert alert : alertRepository.findActivePreview(LocalDateTime.now(), limit)) {
            AlertStage stage = AlertStage.of(alert.getTotalScore());
            messages.add(new EmployeeMessageResponse(
                    ALERT + "-" + alert.getId(), alert.getCreatedAt(), "리스크 " + stage.getLabel(),
                    stage == AlertStage.CAUTION || stage == AlertStage.ALERT,
                    alert.getCompany().getCompanyName(),
                    score(alert) + (alert.getReasons() == null || alert.getReasons().isBlank()
                            ? "" : " · " + alert.getReasons()),
                    "/bank/loan/alerts/" + alert.getId(), false));
        }
        for (Loan loan : loanQueryRepository.findPendingApproval(limit)) {
            messages.add(new EmployeeMessageResponse(
                    LOAN + "-" + loan.getId(), loan.getCreatedAt(), "승인 대기", false,
                    loanDetail(loan), "생산자금 대출 승인 대기", "/bank/loan/loans/" + loan.getId(), false));
        }
        for (Loan loan : loanQueryRepository.findByStatus(LoanStatus.OVERDUE, limit)) {
            String id = OVERDUE + "-" + loan.getId();
            if (!read.contains(id)) {
                messages.add(new EmployeeMessageResponse(
                        id, loan.getUpdatedAt() == null ? loan.getCreatedAt() : loan.getUpdatedAt(), "상환 지연", true,
                        loanDetail(loan), "대출 상환 지연", "/bank/loan/loans/" + loan.getId(), true));
            }
        }
        return messages;
    }

    private List<EmployeeMessageResponse> signupMessages(Pageable limit) {
        List<EmployeeMessageResponse> messages = new ArrayList<>();
        for (Company company : companyRepository.findByStatusOrderByCreatedAtDescIdDesc(
                CompanyStatus.PENDING, limit)) {
            messages.add(new EmployeeMessageResponse(
                    SIGNUP + "-" + company.getId(), company.getCreatedAt(), "가입 승인 대기", false,
                    company.getCompanyName(), "기업 가입 신청 · 사업자번호 " + company.getBusinessNumber(),
                    "/bank/ops/signups/" + company.getId(), false));
        }
        return messages;
    }

    private static String score(Alert alert) {
        return (alert.getTotalScore() == null ? "0" : alert.getTotalScore().stripTrailingZeros().toPlainString())
                + "점";
    }

    @Transactional
    public void read(String messageId, Jwt jwt) {
        Employee employee = currentEmployeeProvider.require(jwt);
        Matcher matcher = messageId == null ? null : MESSAGE_ID.matcher(messageId);
        if (matcher == null || !matcher.matches()) {
            throw new GeneralException(MessageErrorCode.MESSAGE_NOT_FOUND);
        }
        String source = matcher.group(1);
        Long targetId = Long.valueOf(matcher.group(2));
        if (ACTION_SOURCES.contains(source)) {
            throw new GeneralException(MessageErrorCode.MESSAGE_NOT_READABLE);
        }
        boolean exists = switch (source) {
            case NOTICE -> messageLogRepository.existsNotice(targetId);
            case OVERDUE -> loanQueryRepository.existsByIdAndStatus(targetId, LoanStatus.OVERDUE);
            default -> false;
        };
        if (!exists) {
            throw new GeneralException(MessageErrorCode.MESSAGE_NOT_FOUND);
        }
        if (messageLogRepository.existsRead(employee.getId(), messageId)) {
            return;
        }
        logRepository.save(Log.builder()
                .actionType(LogActionType.READ_MESSAGE)
                .outcome(LogOutcome.SUCCESS)
                .reason(messageId)
                .targetId(targetId)
                .employee(employee)
                .build());
    }

    private String loanDetail(Loan loan) {
        Long supplierId = orderRepository.findById(loan.getOrderId()).orElseThrow().getSupplierId();
        return "LN-" + loan.getId() + " " + companyRepository.findById(supplierId).orElseThrow().getCompanyName();
    }

    /** 로그인한 직원의 단말 역할. 프론트(로그인 화면)와 같은 규칙: ADMIN=운영, 직원번호가 loan으로 시작=여신, 나머지=심사 */
    enum ViewRole {
        REVIEW, LOAN, OPS;

        static ViewRole of(Employee employee) {
            if (employee.getRole() == EmployeeRole.ADMIN) {
                return OPS;
            }
            String number = employee.getEmployeeNumber();
            return number != null && number.toLowerCase(Locale.ROOT).startsWith("loan") ? LOAN : REVIEW;
        }
    }
}
