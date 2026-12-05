package wonit.chainone.backend.domain.company.dto.response;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

public record PublicCompanyDetailResponse(
        @JsonUnwrapped PublicCompanyResponse company, OrderCounts myOrders
) {
    public PublicCompanyDetailResponse(PublicCompanyResponse company, long received, long sent) {
        this(company, new OrderCounts(received, sent));
    }

    public record OrderCounts(long received, long sent) {}
}
