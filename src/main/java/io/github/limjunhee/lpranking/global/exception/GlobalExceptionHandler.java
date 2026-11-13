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

    /**
     * 위에서 처리하지 못한 예상 밖의 예외 (명세 §3, 결정 D1) → 500 INTERNAL_ERROR.
     * 원인은 스택 트레이스와 함께 로그에만 남기고, 응답에는 내부 정보를 넣지 않는다.
     *
     * 단, 404(없는 주소)·405(지원하지 않는 메서드)처럼 Spring MVC가 상태 코드를 이미 정해 둔 예외
     * (org.springframework.web.ErrorResponse 구현체)는 500으로 바꾸지 않고 다시 던져서 Spring 기본 처리에 맡긴다.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception e) throws Exception {
        if (e instanceof org.springframework.web.ErrorResponse) {
            throw e;
        }
        log.error("예상하지 못한 예외", e);
        ErrorCode errorCode = ErrorCode.INTERNAL_ERROR;
        return ResponseEntity.status(errorCode.getStatus()).body(ErrorResponse.of(errorCode));
    }

    private ResponseEntity<ErrorResponse> invalidInput(String detail) {
        ErrorCode errorCode = ErrorCode.INVALID_INPUT;
        String message = detail.isBlank()
                ? errorCode.getMessage()
                : errorCode.getMessage() + " (" + detail + ")";
        return ResponseEntity.status(errorCode.getStatus()).body(ErrorResponse.of(errorCode, message));
    }
}
