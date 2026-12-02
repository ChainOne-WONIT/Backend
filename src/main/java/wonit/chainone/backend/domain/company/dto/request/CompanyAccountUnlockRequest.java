package wonit.chainone.backend.domain.company.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CompanyAccountUnlockRequest(@NotBlank @Size(max = 255) String reason) {
}
