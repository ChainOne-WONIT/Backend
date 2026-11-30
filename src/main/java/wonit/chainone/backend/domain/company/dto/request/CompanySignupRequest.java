package wonit.chainone.backend.domain.company.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import java.util.List;

public record CompanySignupRequest(
        @NotBlank @Pattern(regexp = "\\d{10}|\\d{3}-\\d{2}-\\d{5}") String businessNumber,
        @NotBlank String loginId,
        @NotBlank String password,
        @NotBlank String passwordConfirm,
        @NotBlank String companyName,
        @NotBlank String ceoName,
        @NotBlank String industry,
        @NotBlank String postalCode,
        @NotBlank String address,
        @NotBlank String addressDetail,
        @NotBlank String contactName,
        String contactDepartmentPosition,
        @NotBlank String contactPhone,
        @NotBlank @Email String contactEmail,
        @NotEmpty List<@Valid TermConsentRequest> consents
) {
}
