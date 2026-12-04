package wonit.chainone.backend.domain.company.dto.response;

import java.time.LocalDate;
import wonit.chainone.backend.domain.company.enums.Industry;

public record PublicCompanyResponse(
        Long companyId, String companyName, String ceoName, String industry, String businessNo,
        LocalDate establishedOn, String address, String phone, String companyUrl, String stockCode
) {
    PublicCompanyResponse(Long companyId, String companyName, String ceoName, Industry industry, String businessNo,
            LocalDate establishedOn, String address, String phone, String companyUrl, String stockCode) {
        this(companyId, companyName, ceoName, industry == null ? null : industry.getLabel(), businessNo,
                establishedOn, address, phone, companyUrl, stockCode);
    }
}
