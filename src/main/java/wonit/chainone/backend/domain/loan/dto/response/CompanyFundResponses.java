package wonit.chainone.backend.domain.loan.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;

/** 기업 화면의 생산자금·내 정보 응답 */
public final class CompanyFundResponses {
    private CompanyFundResponses() {
    }

    /** 심사 근거로 쓴 받은 발주 (반려·취소 제외) */
    public record Basis(long orderCount, BigDecimal orderAmount, LocalDate asOf) {
    }

    /**
     * 우리 회사의 기업 한도 (기업 하나에 하나, 최대 30억). 받은 발주로 생산자금을 빌리면 이 한도에서 차감된다.
     * status: NONE(신청 없음) · REVIEWING(심사 중) · APPROVED(승인) · REAPPLYING(승인 뒤 재심사 중)
     */
    public record CorpLimit(
            String status,
            String applicationNumber,
            LocalDate appliedAt,
            BigDecimal maxAmount,
            BigDecimal approvedAmount,
            BigDecimal usedAmount,
            Integer approvedScore,
            LocalDate approvedAt,
            LocalDate reappliedAt,
            Basis basis
    ) {
    }

    /** kind: warn(위험을 높인 항목) · good(위험을 낮춘 항목) */
    public record Reason(String text, String kind) {
    }

    public record FundGrade(GradeStatus label, BigDecimal pd, int score, List<Reason> reasons) {
    }

    /** 생산자금을 신청할 수 있는(수락·납품 등록 단계이고 아직 대출이 없는) 받은 발주 */
    public record Applicable(
            Long orderId,
            String orderNumber,
            String itemName,
            String counterpartyName,
            BigDecimal amount,
            String status,
            BigDecimal availableAmount,
            String blockedReason
    ) {
    }

    public record FundLoan(
            Long loanId,
            BigDecimal amount,
            LoanStatus status,
            LocalDate executedOn,
            LocalDate dueDate,
            LocalDateTime repaidAt,
            Long orderId,
            String orderNumber,
            String itemName,
            String counterpartyName,
            LocalDateTime requestedAt,
            /** 이 발주로 빌릴 수 있는 최대 금액 (발주금액 80%와 한도 잔액 중 작은 금액) */
            BigDecimal maxAmount,
            boolean canIncrease
    ) {
    }

    public record Fund(
            CorpLimit limitApplication,
            /** 산출된 등급이 없으면 null */
            FundGrade grade,
            List<Applicable> applicable,
            List<FundLoan> loans
    ) {
    }

    public record Available(BigDecimal amount, String reason) {
    }

    /** 발주 상세의 생산자금 부분. 받은 발주가 아니면 둘 다 null */
    public record OrderLoanStatus(FundLoan loan, Available loanAvailable) {
    }

    public record MyCompany(String name, String bizNo, String ceoName, String industry, String address,
                            String email) {
    }

    /** key: terms · privacy · platformShare · financialInfo · creditInfo */
    public record Consent(Long termId, String key, String label, boolean required, boolean agreed,
                          LocalDateTime agreedAt) {
    }

    public record MyAccount(String loginId, String accountType, LocalDateTime lastLogin,
                            LocalDateTime passwordChangedAt) {
    }

    /** 대금 수령 계좌 (가입 때 등록, 생산자금 한도 신청에 씀). 없으면 null */
    public record PayoutAccount(String bankCode, String accountCode) {
    }

    public record MyInfo(MyCompany company, List<Consent> consents, MyAccount account, PayoutAccount payoutAccount) {
    }
}
