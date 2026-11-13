package io.github.limjunhee.lpranking.riot.exception;

import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;

/**
 * Riot API 호출 실패 (명세 §7.4).
 * BusinessException을 상속해서, 사용자 요청 중에 나면 GlobalExceptionHandler가
 * ErrorCode에 맞는 상태 코드(404·503·500·502)와 공통 에러 형식으로 응답한다.
 */
public class RiotApiException extends BusinessException {

    public RiotApiException(ErrorCode errorCode) {
        super(errorCode);
    }
}
