package io.github.limjunhee.lpranking.global.exception;

import lombok.Getter;

/**
 * 비즈니스 규칙 위반을 나타내는 예외. 서비스에서 throw new BusinessException(ErrorCode.XXX)로 던지면
 * GlobalExceptionHandler가 ErrorCode의 상태 코드와 메시지로 응답을 만든다.
 * RuntimeException을 상속해서 메서드마다 throws를 선언하지 않아도 되고, @Transactional 롤백 대상이 된다.
 */
@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }
}
