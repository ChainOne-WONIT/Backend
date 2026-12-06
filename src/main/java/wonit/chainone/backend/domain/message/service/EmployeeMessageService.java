package wonit.chainone.backend.domain.message.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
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
import wonit.chainone.backend.domain.company.enums.AlertStage;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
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
import wonit.chainone.backend.domain.notice.dto.response.NoticeListResponse;
import wonit.chainone.backend.domain.notice.service.EmployeeNoticeService;
import wonit.chainone.backend.global.exception.GeneralException;

/**
 * 알림은 테이블에 저장하지 않고 조회할 때 만든다.
 * - 처리할 일이 있는 알림(심사 대기, 승인 대기 대출, 경보)은 그 건을 처리하면 빠진다.
 * - 확인용 알림(공지, 지연 안내)은 읽음 처리하면 빠진다. 읽음은 log(READ_MESSAGE, reason = 알림 ID)에 남긴다.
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

    private static final int SOURCE_LIMIT = 50;
    private static final Pattern MESSAGE_ID = Pattern.compile("^([a-z]+)-([1-9][0-9]{0,18})$");
    private static final Set<String> ACTION_SOURCES = Set.of(REVIEW, LOAN, ALERT);
    private static final List<LimitApplicationStatus> REVIEW_WAITING = List.of(
            LimitApplicationStatus.SUBMITTED, LimitApplicationStatus.REVIEWING);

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
        Set<String> read = new HashSet<>(messageLogRepository.findReadMessageIds(employee.getId()));
        Pageable limit = PageRequest.of(0, SOURCE_LIMIT);
        List<EmployeeMessageResponse> messages = new ArrayList<>();

        for (LimitApplication application : limitApplicationRepository.findPendingPreview(
                REVIEW_WAITING, null, null, null, limit)) {
            messages.add(new EmployeeMessageResponse(
                    REVIEW + "-" + application.getId(), application.getCreatedAt(), "심사 대기", false,
                    "한도 신청 심사 대기",
                    application.getApplicationNumber() + " " + application.getSupplierCompany().getCompanyName(),
                    "/bank/review/applications/" + application.getId(), false));
        }
        for (Loan loan : loanQueryRepository.findPendingApproval(limit)) {
            messages.add(new EmployeeMessageResponse(
                    LOAN + "-" + loan.getId(), loan.getCreatedAt(), "승인 대기", false,
                    "대출 승인 대기", loanDetail(loan), "/bank/loan/loans/" + loan.getId(), false));
        }
        for (Alert alert : alertRepository.findActivePreview(LocalDateTime.now(), limit)) {
            messages.add(new EmployeeMessageResponse(
                    ALERT + "-" + alert.getId(), alert.getCreatedAt(), "경보", true,
                    "기업 경보 " + AlertStage.of(alert.getTotalScore()).getLabel(),
                    alert.getCompany().getCompanyName()
                            + (alert.getReasons() == null || alert.getReasons().isBlank()
                            ? "" : " · " + alert.getReasons()),
                    "/bank/review/alerts/" + alert.getCompany().getId(), false));
        }
        for (Loan loan : loanQueryRepository.findByStatus(LoanStatus.OVERDUE, limit)) {
            String id = OVERDUE + "-" + loan.getId();
            if (!read.contains(id)) {
                messages.add(new EmployeeMessageResponse(
                        id, loan.getUpdatedAt() == null ? loan.getCreatedAt() : loan.getUpdatedAt(), "지연", true,
                        "대출 상환 지연", loanDetail(loan), "/bank/loan/loans/" + loan.getId(), true));
            }
        }
        for (Log log : messageLogRepository.findNotices()) {
            String id = NOTICE + "-" + log.getId();
            if (!read.contains(id)) {
                NoticeListResponse.Notice notice = EmployeeNoticeService.toNotice(log);
                messages.add(new EmployeeMessageResponse(
                        id, log.getCreatedAt(), "공지", false, notice.title(),
                        notice.body().isEmpty() ? "" : notice.body().getFirst(),
                        "/bank/review/notices", true));
            }
        }

        messages.sort(Comparator.comparing(EmployeeMessageResponse::createdAt,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return messages;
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
}
