package wonit.chainone.backend.domain.credit.service;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import wonit.chainone.backend.domain.credit.dto.response.CompanyGradeResponse;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.exception.CompanyCreditErrorCode;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.global.exception.GeneralException;

/**
 * 내 최신 등급 조회. 부실확률과 판정 근거는 ChainOne-AI가 만들어 grade 테이블에 저장한 값을 보여준다.
 * grade.explanation은 [{"type": "NEGATIVE"|"POSITIVE", "message": "..."}] 형식의 JSON 배열이다.
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CompanyGradeService {
    private static final TypeReference<List<Factor>> FACTOR_LIST = new TypeReference<>() {
    };
    // 공지·규정의 안정 기준(4%)이 50점, 제외 기준(8%)이 75점, 20% 이상이 100점
    private static final double STABLE_LIMIT = 0.04;
    private static final double EXCLUDED_LIMIT = 0.08;

    private final GradeRepository gradeRepository;
    private final JsonMapper jsonMapper;

    public CompanyGradeResponse myGrade(Long companyId) {
        Grade grade = gradeRepository.findFirstByCompanyIdOrderByCalculatedAtDescIdDesc(companyId)
                .orElseThrow(() -> new GeneralException(CompanyCreditErrorCode.CREDIT_RISK_NOT_EVALUATED));
        return new CompanyGradeResponse(grade.getId(), grade.getGradeStatus(), grade.getDefaultProbability(),
                score(grade.getDefaultProbability()), grade.getCalculatedAt(), grade.getTriggerType(),
                reasons(grade));
    }

    // 부실확률을 화면 게이지용 0~100 위험 점수로 바꾼다. 높을수록 위험하다
    static Integer score(BigDecimal defaultProbability) {
        if (defaultProbability == null) {
            return null;
        }
        double p = defaultProbability.doubleValue();
        double score;
        if (p <= STABLE_LIMIT) {
            score = p / STABLE_LIMIT * 50;
        } else if (p <= EXCLUDED_LIMIT) {
            score = 50 + (p - STABLE_LIMIT) / (EXCLUDED_LIMIT - STABLE_LIMIT) * 25;
        } else {
            score = 75 + Math.min(1.0, (p - EXCLUDED_LIMIT) / 0.12) * 25;
        }
        return (int) Math.max(0, Math.min(100, Math.round(score)));
    }

    private List<CompanyGradeResponse.Reason> reasons(Grade grade) {
        String explanation = grade.getExplanation();
        if (explanation == null || explanation.isBlank()) {
            return List.of();
        }
        try {
            return jsonMapper.readValue(explanation, FACTOR_LIST).stream()
                    .filter(factor -> factor.message() != null && !factor.message().isBlank())
                    .map(factor -> new CompanyGradeResponse.Reason(factor.message(), kind(factor.type())))
                    .toList();
        } catch (JacksonException e) {
            // JSON이 아닌 예전 설명은 줄마다 근거 하나로 보여준다
            log.warn("등급 근거를 JSON으로 읽지 못함: gradeId={}", grade.getId());
            return Arrays.stream(explanation.split("\\R"))
                    .map(String::trim)
                    .filter(line -> !line.isEmpty())
                    .map(line -> new CompanyGradeResponse.Reason(line, null))
                    .toList();
        }
    }

    private String kind(String type) {
        if ("NEGATIVE".equals(type)) {
            return "warn";
        }
        if ("POSITIVE".equals(type)) {
            return "good";
        }
        return null;
    }

    record Factor(String type, String message) {
    }
}
