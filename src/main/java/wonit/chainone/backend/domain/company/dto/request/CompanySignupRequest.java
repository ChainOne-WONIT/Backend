package wonit.chainone.backend.domain.company.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import wonit.chainone.backend.domain.company.enums.Industry;

public record CompanySignupRequest(
        @NotBlank @Pattern(regexp = "\\d{10}|\\d{3}-\\d{2}-\\d{5}") String businessNumber,
        @NotBlank @Size(min = 6, max = 20)
        @Pattern(regexp = "[a-z0-9]+") String loginId,
        @NotBlank @Size(min = 8, max = 20)
        @Pattern(regexp = "(?=.*[A-Za-z])(?=.*\\d)(?=.*\\p{Punct})[A-Za-z\\d\\p{Punct}]+") String password,
        @NotBlank String passwordConfirm,
        @NotBlank String companyName,
        @NotBlank String ceoName,
        @NotNull Industry industry,
        @NotBlank String postalCode,
        @NotBlank String address,
        @NotBlank String addressDetail,
        @NotBlank String contactName,
        String contactDepartmentPosition,
        @NotBlank @Pattern(regexp = "010-?\\d{4}-?\\d{4}") String contactPhone,
        @NotBlank @Email String contactEmail,
        @NotNull @Valid SignupNotificationPreferences notificationPreferences,
        @NotEmpty List<@Valid TermConsentRequest> consents,
        @NotNull @Valid SignupPayoutAccount payoutAccount
) {
}
