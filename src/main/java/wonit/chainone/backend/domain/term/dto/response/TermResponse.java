package wonit.chainone.backend.domain.term.dto.response;

import wonit.chainone.backend.domain.term.entity.Term;

public record TermResponse(Long id, String termType, String version, String termTitle, String termUrl) {
    public static TermResponse from(Term term) {
        return new TermResponse(term.getId(), term.getTermType(), term.getVersion(), term.getTermTitle(),
                term.getTermUrl());
    }
}
