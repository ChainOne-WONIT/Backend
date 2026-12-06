package wonit.chainone.backend.domain.company.client;

import lombok.Getter;

/**
 * AI 서버 위험등급 평가 실패.
 * status는 HTTP 상태 코드이며, 연결 실패나 타임아웃이면 null입니다.
 * code는 AI 서버가 보낸 오류 코드(예: AI_INPUT_DATA_MISSING)이며, 없으면 null입니다.
 */
@Getter
public class RiskAssessmentException extends RuntimeException {
    public static final String MODEL_NOT_READY = "AI_MODEL_NOT_READY";

    private final Integer status;
    private final String code;

    public RiskAssessmentException(Integer status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public RiskAssessmentException(String message, Throwable cause) {
        super(message, cause);
        this.status = null;
        this.code = null;
    }

    /** 모델이 준비되지 않았으면 다른 기업도 실패하므로 이번 회차를 멈춥니다. */
    public boolean isModelNotReady() {
        return MODEL_NOT_READY.equals(code) || Integer.valueOf(503).equals(status);
    }
}
