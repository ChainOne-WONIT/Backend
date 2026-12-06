package wonit.chainone.backend.domain.company.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 가입할 때 등록하는 대금 수령 계좌. 생산자금 한도 신청·대출 실행·회수에 이 계좌를 쓴다.
 * bankCode: 금융기관 코드 3자리 (예: 020 우리은행), accountCode: 숫자와 '-' 10~20자
 */
public record SignupPayoutAccount(
        @NotBlank @Pattern(regexp = "\\d{3}") String bankCode,
        @NotBlank @Pattern(regexp = "(?=(?:\\D*\\d){10,14}\\D*$)[\\d-]{10,20}") String accountCode
) {
}
