package wonit.chainone.backend.domain.credit.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.company.repository.CreditInfoRepository;
import wonit.chainone.backend.domain.credit.dto.response.CreditRiskFactorResponse;
import wonit.chainone.backend.domain.credit.dto.response.CreditRiskResponse;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.enums.GradeTriggerType;
import wonit.chainone.backend.domain.credit.exception.CreditRiskErrorCode;
import wonit.chainone.backend.domain.credit.model.CreditRiskAssessment;
import wonit.chainone.backend.domain.credit.model.CreditRiskFactorExtractor;
import wonit.chainone.backend.domain.credit.model.CreditRiskModel;
import wonit.chainone.backend.domain.credit.model.RiskFactor;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@Slf4j
@Service
@RequiredArgsConstructor
public class CreditRiskService {
    private static final TypeReference<List<CreditRiskFactorResponse>> FACTOR_LIST = new TypeReference<>() {
    };

    private final GradeRepository gradeRepository;
    private final CreditInfoRepository creditInfoRepository;
    private final CompanyRepository companyRepository;
    private final CreditRiskModel creditRiskModel;
    private final CreditRiskFactorExtractor factorExtractor;
    private final CreditRiskExplanationGenerator explanationGenerator;
    private final JsonMapper jsonMapper;

    /** 기업 본인의 최신 신용위험 평가를 조회한다. */
    @Transactional(readOnly = true)
    public CreditRiskResponse getCreditRisk(Long companyId) {
        Grade grade = gradeRepository.findFirstByCompanyIdOrderByIdDesc(companyId)
                .orElseThrow(() -> new GeneralException(CreditRiskErrorCode.CREDIT_RISK_NOT_EVALUATED));
        return new CreditRiskResponse(
                CreditRiskModel.toScore(grade.getDefaultProbability()),
                grade.getGradeStatus(),
                grade.getDefaultProbability(),
                grade.getCalculatedAt(),
                parseFactors(grade));
    }

    /**
     * 최신 신용정보 스냅샷으로 평가하고 결과를 새 Grade로 저장한다.
     * 확률·판정은 규칙 모델이 계산하고, Claude는 근거 문장만 다듬는다.
     * Claude 호출이 DB 커넥션을 붙잡지 않도록 이 메서드에는 트랜잭션을 걸지 않는다.
     */
    public Grade evaluate(Long companyId, GradeTriggerType triggerType) {
        List<CreditInfo> snapshots = creditInfoRepository.findTop2ByCompanyIdOrderByIdDesc(companyId);
        if (snapshots.isEmpty()) {
            throw new GeneralException(CreditRiskErrorCode.CREDIT_INFO_NOT_FOUND);
        }
        CreditInfo current = snapshots.get(0);
        CreditInfo previous = snapshots.size() > 1 ? snapshots.get(1) : null;

        CreditRiskAssessment assessment = creditRiskModel.assess(current, previous);
        List<RiskFactor> factors = factorExtractor.extract(current, previous);
        List<String> messages = explanationGenerator.explain(factors);

        List<CreditRiskFactorResponse> explanation = new ArrayList<>();
        for (int i = 0; i < factors.size(); i++) {
            explanation.add(new CreditRiskFactorResponse(factors.get(i).type(), messages.get(i)));
        }

        Grade grade = Grade.builder()
                .company(companyRepository.getReferenceById(companyId))
                .defaultProbability(assessment.defaultProbability())
                .gradeStatus(assessment.gradeStatus())
                .calculatedAt(LocalDateTime.now())
                .triggerType(triggerType)
                .explanation(jsonMapper.writeValueAsString(explanation))
                .build();
        return gradeRepository.save(grade);
    }

    private List<CreditRiskFactorResponse> parseFactors(Grade grade) {
        if (grade.getExplanation() == null || grade.getExplanation().isBlank()) {
            return List.of();
        }
        try {
            return jsonMapper.readValue(grade.getExplanation(), FACTOR_LIST);
        } catch (JacksonException e) {
            // JSON 도입 전에 저장된 평문 설명 등은 근거 없이 보여준다.
            log.warn("평가 근거를 읽지 못함: gradeId={}", grade.getId());
            return List.of();
        }
    }
}
