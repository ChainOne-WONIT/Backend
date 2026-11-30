package wonit.chainone.backend.domain.company.dto.response;

import java.time.LocalDate;

public record PublicCompanyResponse(
        Long companyId, String companyName, String ceoName, String industry, String businessNo,
        LocalDate establishedOn, String address, String phone, String companyUrl, String stockCode
) {}
