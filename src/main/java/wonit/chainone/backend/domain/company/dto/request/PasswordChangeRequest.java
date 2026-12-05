package wonit.chainone.backend.domain.company.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PasswordChangeRequest(
        @NotBlank(message = "현재 비밀번호는 필수입니다.") String currentPassword,
        // 기업 가입(CompanySignupRequest)의 비밀번호 규칙과 같다.
        @NotBlank(message = "새 비밀번호는 필수입니다.")
        @Size(min = 8, max = 20, message = "새 비밀번호는 8자 이상 20자 이하여야 합니다.")
        @Pattern(regexp = "(?=.*[A-Za-z])(?=.*\\d)(?=.*\\p{Punct})[A-Za-z\\d\\p{Punct}]+",
                message = "새 비밀번호는 영문, 숫자, 특수문자를 모두 포함해야 합니다.") String newPassword
) {
}
