package wonit.chainone.backend.domain.company.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SignupRejectionRequest(@NotBlank @Size(max = 255) String reason) {
}
