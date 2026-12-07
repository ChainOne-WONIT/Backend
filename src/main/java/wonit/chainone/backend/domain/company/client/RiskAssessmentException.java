package wonit.chainone.backend.domain.company.client;

import lombok.Getter;

/**
 * AI 서버 위험 점수 평가 실패.
 * status는 HTTP 상태 코드이며, 연결 실패나 타임아웃이면 null입니다.
 * code는 AI 서버가 보낸 오류 코드(예: AI_INPUT_DATA_MISSING)이며, 없으면 null입니다.
 */
@Getter
public class RiskAssessmentException extends RuntimeException {
    public static final String MODEL_NOT_READY = "AI_MODEL_NOT_READY";

    private final Integer status;
    private final String code;
    /** 성공 응답인데 약속한 필드(result.riskScore)가 없는 경우. 기업 데이터가 아니라 연동 규격 문제입니다. */
    private final boolean contractViolation;

    public RiskAssessmentException(Integer status, String code, String message) {
        this(status, code, message, false);
    }

    public RiskAssessmentException(String message, Throwable cause) {
        super(message, cause);
        this.status = null;
        this.code = null;
        this.contractViolation = false;
    }

    private RiskAssessmentException(Integer status, String code, String message, boolean contractViolation) {
        super(message);
        this.status = status;
        this.code = code;
        this.contractViolation = contractViolation;
    }

    public static RiskAssessmentException contractViolation(Integer status, String code, String message) {
        return new RiskAssessmentException(status, code, message, true);
    }

    /** 모델이 준비되지 않았으면 다른 기업도 실패합니다. */
    public boolean isModelNotReady() {
        return MODEL_NOT_READY.equals(code) || Integer.valueOf(503).equals(status);
    }

    /**
     * 이번 회차를 멈춰야 하는 실패인지 판단합니다.
     * 모델 미준비와 응답 규격 불일치는 특정 기업이 아니라 모든 기업에 똑같이 일어나므로,
     * 기업별로 건너뛰면 아무것도 갱신되지 않은 채 Job이 성공으로 끝납니다. 그래서 Job을 실패시킵니다.
     */
    public boolean shouldStopJob() {
        return contractViolation || isModelNotReady();
    }
}
