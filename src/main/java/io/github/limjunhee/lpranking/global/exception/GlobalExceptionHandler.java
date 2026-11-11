package io.github.limjunhee.lpranking.global.exception;

import java.util.stream.Collectors;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import lombok.extern.slf4j.Slf4j;

/**
 * 컨트롤러에서 발생한 예외를 공통 형식(ErrorResponse)으로 바꿔 응답한다.
 * 덕분에 컨트롤러·서비스에는 try-catch 없이 예외만 던지면 된다.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 서비스에서 던진 비즈니스 예외 → ErrorCode에 정의된 상태 코드와 메시지 */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusinessException(BusinessException e) {
        ErrorCode errorCode = e.getErrorCode();
        if (errorCode.getStatus().is5xxServerError()) {
            log.error("서버 측 비즈니스 예외: {}", errorCode, e);
        }
        return ResponseEntity.status(errorCode.getStatus()).body(ErrorResponse.of(errorCode));
    }

    /** @Valid @RequestBody 검증 실패 → 어떤 필드가 왜 틀렸는지 메시지에 포함 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleMethodArgumentNotValid(MethodArgumentNotValidException e) {
        String detail = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return invalidInput(detail);
    }

    /** @RequestParam, @PathVariable 등에 붙인 검증 어노테이션(@Max 등) 실패 */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleHandlerMethodValidation(HandlerMethodValidationException e) {
        String detail = e.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> result.getMethodParameter().getParameterName() + ": " + error.getDefaultMessage()))
                .collect(Collectors.joining(", "));
        return invalidInput(detail);
    }

    /** JSON 문법 오류, 타입이 맞지 않는 값 등으로 요청 본문을 읽을 수 없을 때 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleHttpMessageNotReadable(HttpMessageNotReadableException e) {
        return invalidInput("요청 본문(JSON) 형식이 올바르지 않습니다");
    }

    /** /api/leagues/abc 처럼 경로·쿼리 값의 타입이 맞지 않을 때 */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleMethodArgumentTypeMismatch(MethodArgumentTypeMismatchException e) {
        return invalidInput(e.getName() + ": 값의 형식이 올바르지 않습니다");
    }

    private ResponseEntity<ErrorResponse> invalidInput(String detail) {
        ErrorCode errorCode = ErrorCode.INVALID_INPUT;
        String message = detail.isBlank()
                ? errorCode.getMessage()
                : errorCode.getMessage() + " (" + detail + ")";
        return ResponseEntity.status(errorCode.getStatus()).body(ErrorResponse.of(errorCode, message));
    }
}
