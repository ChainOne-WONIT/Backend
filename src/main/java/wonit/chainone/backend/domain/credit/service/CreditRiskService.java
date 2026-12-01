package wonit.chainone.backend.domain.credit.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import wonit.chainone.backend.domain.credit.dto.response.CreditRiskFactorResponse;
import wonit.chainone.backend.domain.credit.dto.response.CreditRiskResponse;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.exception.CreditRiskErrorCode;
import wonit.chainone.backend.domain.credit.model.RiskScore;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.global.exception.GeneralException;

/**
 * 신용위험 평가 조회. 부실확률과 평가 근거는 ChainOne-AI(LightGBM + SHAP, 근거 문장)가 만들고
 * grade 테이블에 저장된 값을 그대로 보여준다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CreditRiskService {
    private static final TypeReference<List<CreditRiskFactorResponse>> FACTOR_LIST = new TypeReference<>() {
    };

    private final GradeRepository gradeRepository;
    private final JsonMapper jsonMapper;

    /** 기업 본인의 최신 신용위험 평가를 조회한다. */
    @Transactional(readOnly = true)
    public CreditRiskResponse getCreditRisk(Long companyId) {
        Grade grade = gradeRepository.findFirstByCompanyIdOrderByIdDesc(companyId)
                .orElseThrow(() -> new GeneralException(CreditRiskErrorCode.CREDIT_RISK_NOT_EVALUATED));
        return new CreditRiskResponse(
                RiskScore.of(grade.getDefaultProbability()),
                grade.getGradeStatus(),
                grade.getDefaultProbability(),
                grade.getCalculatedAt(),
                parseFactors(grade));
    }

    private List<CreditRiskFactorResponse> parseFactors(Grade grade) {
        if (grade.getExplanation() == null || grade.getExplanation().isBlank()) {
            return List.of();
        }
        try {
            return jsonMapper.readValue(grade.getExplanation(), FACTOR_LIST);
        } catch (JacksonException e) {
            // JSON 형식이 아닌 예전 설명은 근거 없이 보여준다.
            log.warn("평가 근거를 읽지 못함: gradeId={}", grade.getId());
            return List.of();
        }
    }
}
