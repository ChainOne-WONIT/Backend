package wonit.chainone.backend.global.handler;


import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.code.BaseErrorCode;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

import java.util.List;

@Slf4j
@RestControllerAdvice(annotations = RestController.class)
public class GlobalExceptionHandler {

    /**
     * 직접 정의한 비즈니스 예외 처리
     */
    @ExceptionHandler(GeneralException.class)
    public ResponseEntity<ApiResponse<Object>> handleGeneralException(
            GeneralException e
    ) {
        BaseErrorCode errorCode = e.getErrorCode();

        log.warn(
                "GeneralException: code={}, message={}",
                errorCode.getCode(),
                errorCode.getMessage()
        );

        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .body(ApiResponse.onFailure(
                        errorCode,
                        e.getMessage()
                ));
    }

    /**
     * @RequestBody에 대한 @Valid 검증 실패 처리
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Object>> handleValidationException(
            MethodArgumentNotValidException e
    ) {
        List<String> errors = e.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(fieldError -> String.format(
                        "[%s] %s",
                        fieldError.getField(),
                        fieldError.getDefaultMessage()
                ))
                .toList();

        log.warn("Request body validation failed: {}", errors);

        BaseErrorCode errorCode =
                GeneralErrorCode.INVALID_PARAMETER;

        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .body(ApiResponse.onFailure(
                        errorCode,
                        errors
                ));
    }

    /**
     * @PathVariable, @RequestParam 등의 제약 조건 검증 실패 처리
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Object>>
    handleConstraintViolationException(
            ConstraintViolationException e
    ) {
        List<String> errors = e.getConstraintViolations()
                .stream()
                .map(violation -> String.format(
                        "[%s] %s",
                        violation.getPropertyPath(),
                        violation.getMessage()
                ))
                .toList();

        log.warn("Parameter validation failed: {}", errors);

        BaseErrorCode errorCode =
                GeneralErrorCode.INVALID_PARAMETER;

        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .body(ApiResponse.onFailure(
                        errorCode,
                        errors
                ));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<Object>> handleAuthenticationException(
            AuthenticationException e
    ) {
        BaseErrorCode errorCode = AuthErrorCode.LOGIN_FAILED;

        log.warn("Login failed");

        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .body(ApiResponse.onFailure(errorCode, null));
    }
    /**
     * JSON 문법 오류 또는 타입 불일치 처리
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Object>> handleJsonException(
            HttpMessageNotReadableException e
    ) {
        log.warn("JSON parse error: {}", e.getClass().getSimpleName());

        BaseErrorCode errorCode =
                GeneralErrorCode.INVALID_PARAMETER;

        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .body(ApiResponse.onFailure(
                        errorCode,
                        "입력값이 잘못되었습니다. JSON 형식을 확인해주세요."
                ));
    }

    /**
     * 필수 @RequestParam 누락 처리
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Object>> handleMissingParameter(MissingServletRequestParameterException e) {
        BaseErrorCode errorCode = GeneralErrorCode.INVALID_PARAMETER;
        log.warn("Missing request parameter: {}", e.getParameterName());
        return ResponseEntity.status(errorCode.getHttpStatus())
                .body(ApiResponse.onFailure(errorCode, e.getParameterName() + " 값이 필요합니다."));
    }

    /**
     * 컨트롤러 메서드 파라미터 제약 조건(@NotBlank 등) 검증 실패 처리
     */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiResponse<Object>> handleHandlerMethodValidation(HandlerMethodValidationException e) {
        List<String> errors = e.getParameterValidationResults()
                .stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> String.format("[%s] %s",
                                result.getMethodParameter().getParameterName(), error.getDefaultMessage())))
                .toList();
        log.warn("Parameter validation failed: {}", errors);
        BaseErrorCode errorCode = GeneralErrorCode.INVALID_PARAMETER;
        return ResponseEntity.status(errorCode.getHttpStatus())
                .body(ApiResponse.onFailure(errorCode, errors));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Object>> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        BaseErrorCode errorCode = GeneralErrorCode.INVALID_PARAMETER;
        log.warn("Invalid request parameter: {}", e.getName());
        return ResponseEntity.status(errorCode.getHttpStatus())
                .body(ApiResponse.onFailure(errorCode, e.getName() + " 값이 올바르지 않습니다."));
    }

    /**
     * 별도로 처리되지 않은 모든 예외 처리
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Object>> handleException(
            Exception e
    ) {
        log.error("Unhandled exception occurred", e);

        BaseErrorCode errorCode =
                GeneralErrorCode.INTERNAL_SERVER_ERROR;

        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .body(ApiResponse.onFailure(
                        errorCode,
                        "서버 내부 오류가 발생했습니다."
                ));
    }
}
