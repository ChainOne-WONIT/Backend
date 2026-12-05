package wonit.chainone.backend.domain.auth.dto.response;

public record EmployeeNetworkResponse(boolean allowed, String networkName, String ip) {
}
