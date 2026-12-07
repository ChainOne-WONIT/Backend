package wonit.chainone.backend.domain.credit.enums;

import java.util.List;

/** 행원 심사 목록 화면 구분: 심사 대기(진행 중) / 심사 완료(승인·반려) */
public enum ReviewStatusGroup {
    PENDING(List.of(LimitApplicationStatus.SUBMITTED, LimitApplicationStatus.REVIEWING,
            LimitApplicationStatus.PENDING_GUARANTEE)),
    DONE(List.of(LimitApplicationStatus.APPROVED, LimitApplicationStatus.BANK_REJECTED,
            LimitApplicationStatus.GUARANTEE_REJECTED));

    private final List<LimitApplicationStatus> statuses;

    ReviewStatusGroup(List<LimitApplicationStatus> statuses) {
        this.statuses = statuses;
    }

    public List<LimitApplicationStatus> statuses() {
        return statuses;
    }
}
