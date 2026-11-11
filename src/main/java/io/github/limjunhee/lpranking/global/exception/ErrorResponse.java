package io.github.limjunhee.lpranking.global.exception;

/**
 * 모든 에러 응답의 공통 형식.
 * { "code": "LEAGUE_NOT_FOUND", "message": "리그를 찾을 수 없습니다." }
 */
public record ErrorResponse(String code, String message) {

    public static ErrorResponse of(ErrorCode errorCode) {
        return new ErrorResponse(errorCode.name(), errorCode.getMessage());
    }

    /** 기본 메시지 대신 상세 메시지를 쓸 때 (예: Validation 실패 필드 안내) */
    public static ErrorResponse of(ErrorCode errorCode, String message) {
        return new ErrorResponse(errorCode.name(), message);
    }
}
