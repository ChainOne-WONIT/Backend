package wonit.chainone.backend.domain.credit.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.account.repository.AccountRepository;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.company.repository.CreditInfoRepository;
import wonit.chainone.backend.domain.credit.dto.request.LimitApplyRequest;
import wonit.chainone.backend.domain.credit.dto.response.CompanyLimitResponse;
import wonit.chainone.backend.domain.credit.dto.response.LimitApplyResponse;
import wonit.chainone.backend.domain.credit.entity.ApplicationConsent;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.GradeTriggerType;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.enums.ReviewResult;
import wonit.chainone.backend.domain.credit.exception.CompanyCreditErrorCode;
import wonit.chainone.backend.domain.credit.repository.ApplicationConsentRepository;
import wonit.chainone.backend.domain.credit.repository.CreditLimitRepository;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.order.repository.OrderFundRepository;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.repository.TermRepository;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CompanyLimitService {
    // 한도 신청 약정 약관의 term_type
    public static final String LIMIT_APPLICATION_TERM_TYPE = "LIMIT_APPLICATION";

    private static final Set<LimitApplicationStatus> IN_PROGRESS = EnumSet.of(
            LimitApplicationStatus.SUBMITTED,
            LimitApplicationStatus.REVIEWING,
            LimitApplicationStatus.PENDING_GUARANTEE);

    private final LimitApplicationRepository applicationRepository;
    private final CreditLimitRepository creditLimitRepository;
    private final OrderFundRepository orderRepository;
    private final CompanyRepository companyRepository;
    private final AccountRepository accountRepository;
    private final CreditInfoRepository creditInfoRepository;
    private final TermRepository termRepository;
    private final ApplicationConsentRepository consentRepository;
    private final GradeRepository gradeRepository;
    private final JsonMapper jsonMapper;

    public List<CompanyLimitResponse> myLimits(Long companyId) {
        // 거래 상대마다 가장 최근 신청 하나
        Map<Long, LimitApplication> latestByBuyer = new LinkedHashMap<>();
        for (LimitApplication application : applicationRepository.findAllBySupplier(companyId)) {
            latestByBuyer.putIfAbsent(application.getBuyerCompany().getId(), application);
        }
        Map<Long, CreditLimit> limits = latestByBuyer.isEmpty() ? Map.of()
                : creditLimitRepository.findByApplicationIds(latestByBuyer.values().stream()
                                .map(LimitApplication::getId).toList()).stream()
                        .collect(Collectors.toMap(c -> c.getLimitApplication().getId(), Function.identity()));

        List<CompanyLimitResponse> rows = new ArrayList<>();
        for (LimitApplication application : latestByBuyer.values()) {
            CreditLimit limit = limits.get(application.getId());
            rows.add(new CompanyLimitResponse(
                    application.getBuyerCompany().getId(), application.getBuyerCompany().getCompanyName(),
                    application.getId(), application.getStatus().name(), application.getCreatedAt(),
                    limit == null ? null : limit.getApprovedAmount(),
                    limit == null ? null : limit.getUsedAmount(),
                    limit == null ? null : limit.getEndDate()));
        }
        // 수락된 발주는 있는데 아직 신청하지 않은 거래 상대
        for (Company buyer : new LinkedHashSet<>(orderRepository.findAcceptedBuyers(companyId))) {
            if (!latestByBuyer.containsKey(buyer.getId())) {
                rows.add(new CompanyLimitResponse(buyer.getId(), buyer.getCompanyName(), null,
                        CompanyLimitResponse.NONE, null, null, null, null));
            }
        }
        rows.sort(Comparator.comparingInt((CompanyLimitResponse row) -> displayOrder(row.status()))
                .thenComparing(CompanyLimitResponse::buyerCompanyName,
                        Comparator.nullsLast(Comparator.naturalOrder())));
        return rows;
    }

    @Transactional
    public LimitApplyResponse apply(Long companyId, LimitApplyRequest request) {
        Company supplier = companyRepository.findById(companyId)
                .orElseThrow(() -> new GeneralException(AuthErrorCode.ACCESS_DENIED));
        Account account = accountRepository.findById(request.accountId())
                .filter(found -> companyId.equals(found.getCompany().getId()))
                .orElseThrow(() -> new GeneralException(AuthErrorCode.ACCESS_DENIED));
        List<Term> agreedTerms = agreedTerms(request.termIds());

        Long buyerId = request.buyerCompanyId();
        if (!orderRepository.existsAccepted(companyId, buyerId)) {
            throw new GeneralException(CompanyCreditErrorCode.NO_ACCEPTED_ORDER);
        }
        checkNoOpenApplication(companyId, buyerId);
        Company buyer = companyRepository.findById(buyerId)
                .orElseThrow(() -> new GeneralException(CompanyCreditErrorCode.NO_ACCEPTED_ORDER));
        CreditInfo creditInfo = creditInfoRepository.findFirstByCompanyIdOrderByIdDesc(companyId)
                .orElseThrow(() -> new GeneralException(CompanyCreditErrorCode.CREDIT_INFO_NOT_FOUND));

        List<String> exclusionReasons = exclusionReasons(creditInfo);
        ReviewResult systemResult = exclusionReasons.isEmpty() ? ReviewResult.PASS : ReviewResult.EXCLUDE;
        LimitApplication application = applicationRepository.saveAndFlush(LimitApplication.builder()
                .supplierCompany(supplier)
                .buyerCompany(buyer)
                .account(account)
                .creditInfo(creditInfo)
                .status(LimitApplicationStatus.SUBMITTED)
                .systemResult(systemResult)
                .build());

        LocalDateTime now = LocalDateTime.now();
        consentRepository.saveAll(agreedTerms.stream()
                .map(term -> ApplicationConsent.builder()
                        .limitApplication(application).term(term).agreedAt(now).build())
                .toList());
        gradeRepository.save(applicationGrade(supplier, exclusionReasons, now));
        return new LimitApplyResponse(application.getId(), application.getStatus(), application.getCreatedAt());
    }

    // 보낸 약관이 모두 한도 신청 약관이고, 필수 약관을 빠짐없이 포함하는지
    private List<Term> agreedTerms(List<Long> termIds) {
        Map<Long, Term> activeTerms = termRepository.findAllByActiveTrueAndTermType(LIMIT_APPLICATION_TERM_TYPE)
                .stream().collect(Collectors.toMap(Term::getId, Function.identity()));
        Set<Long> agreedIds = new LinkedHashSet<>(termIds);
        if (!activeTerms.keySet().containsAll(agreedIds)) {
            throw new GeneralException(CompanyCreditErrorCode.INVALID_TERM);
        }
        boolean missingRequired = activeTerms.values().stream()
                .anyMatch(term -> term.isRequiredForSignup() && !agreedIds.contains(term.getId()));
        if (missingRequired) {
            throw new GeneralException(CompanyCreditErrorCode.REQUIRED_TERM_NOT_AGREED);
        }
        return agreedIds.stream().map(activeTerms::get).toList();
    }

    private void checkNoOpenApplication(Long companyId, Long buyerId) {
        List<LimitApplication> applications = applicationRepository.findBySupplierAndBuyer(companyId, buyerId);
        if (applications.stream().anyMatch(a -> IN_PROGRESS.contains(a.getStatus()))) {
            throw new GeneralException(CompanyCreditErrorCode.LIMIT_APPLICATION_IN_PROGRESS);
        }
        List<Long> approvedIds = applications.stream()
                .filter(a -> a.getStatus() == LimitApplicationStatus.APPROVED)
                .map(LimitApplication::getId)
                .toList();
        if (approvedIds.isEmpty()) {
            return;
        }
        // 승인됐지만 한도가 아직 없거나 보증 기간이 남은 경우는 다시 신청할 수 없다
        LocalDate today = LocalDate.now();
        List<CreditLimit> limits = creditLimitRepository.findByApplicationIds(approvedIds);
        boolean hasUsableLimit = limits.size() < approvedIds.size()
                || limits.stream().anyMatch(limit -> !limit.getEndDate().isBefore(today));
        if (hasUsableLimit) {
            throw new GeneralException(CompanyCreditErrorCode.LIMIT_ALREADY_APPROVED);
        }
    }

    // 자격 확인: 연체·세금 체납·회생·파산 이력이 있으면 제외
    private List<String> exclusionReasons(CreditInfo creditInfo) {
        List<String> reasons = new ArrayList<>();
        if (Boolean.TRUE.equals(creditInfo.getHasDelinquency())) {
            reasons.add("연체 기록이 있습니다.");
        }
        if (Boolean.TRUE.equals(creditInfo.getHasTaxArrears())) {
            reasons.add("세금 체납 기록이 있습니다.");
        }
        if (Boolean.TRUE.equals(creditInfo.getHasRehabilitation())) {
            reasons.add("회생 절차 이력이 있습니다.");
        }
        if (Boolean.TRUE.equals(creditInfo.getHasBankruptcy())) {
            reasons.add("파산 이력이 있습니다.");
        }
        return reasons;
    }

    /**
     * 신청 시점 등급(trigger_type = APPLICATION).
     * 부실확률은 ChainOne-AI가 만들므로 가장 최근 등급의 부실확률·근거를 이어 쓰고,
     * 자격 확인에서 걸리면 제외(EXCLUDED)와 그 사유를 남긴다. 이전 등급이 없으면 관찰(WATCH)로 둔다.
     */
    private Grade applicationGrade(Company company, List<String> exclusionReasons, LocalDateTime now) {
        Grade latest = gradeRepository.findFirstByCompanyIdOrderByCalculatedAtDescIdDesc(company.getId())
                .orElse(null);
        GradeStatus status;
        String explanation;
        if (!exclusionReasons.isEmpty()) {
            status = GradeStatus.EXCLUDED;
            explanation = jsonMapper.writeValueAsString(exclusionReasons.stream()
                    .map(message -> Map.of("type", "NEGATIVE", "message", message))
                    .toList());
        } else {
            status = latest == null ? GradeStatus.WATCH : latest.getGradeStatus();
            explanation = latest == null ? null : latest.getExplanation();
        }
        return Grade.builder()
                .company(company)
                .defaultProbability(latest == null ? null : latest.getDefaultProbability())
                .gradeStatus(status)
                .calculatedAt(now)
                .triggerType(GradeTriggerType.APPLICATION)
                .explanation(explanation)
                .build();
    }

    // 승인 → 심사 중 → 제외 → 신청 가능 순
    private int displayOrder(String status) {
        if (CompanyLimitResponse.NONE.equals(status)) {
            return 3;
        }
        return switch (LimitApplicationStatus.valueOf(status)) {
            case APPROVED -> 0;
            case SUBMITTED, REVIEWING, PENDING_GUARANTEE -> 1;
            case BANK_REJECTED, GUARANTEE_REJECTED -> 2;
        };
    }
}
