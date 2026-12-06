package wonit.chainone.backend.domain.company.dto.response;

public record SignupTermResponse(Long id, String type, String title, String version,
                                 String url, boolean required) {
}
