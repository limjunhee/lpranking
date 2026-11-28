package io.github.limjunhee.lpranking.global.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 서비스 전체의 에러 코드 목록 (명세 8-5).
 * 응답의 "code"에는 enum 이름이 그대로 들어간다. 예: LEAGUE_NOT_FOUND
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // 공통
    INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다."),

    // 인증
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
    DUPLICATE_EMAIL(HttpStatus.CONFLICT, "이미 사용 중인 이메일입니다."),

    // 리그
    LEAGUE_NOT_FOUND(HttpStatus.NOT_FOUND, "리그를 찾을 수 없습니다."),
    NOT_LEAGUE_MEMBER(HttpStatus.FORBIDDEN, "리그 멤버만 접근할 수 있습니다."),
    NOT_LEAGUE_OWNER(HttpStatus.FORBIDDEN, "리그장만 할 수 있습니다."),
    INVALID_INVITE_CODE(HttpStatus.NOT_FOUND, "유효하지 않은 초대 코드입니다."),
    ALREADY_JOINED(HttpStatus.CONFLICT, "이미 참가한 리그입니다."),
    LEAGUE_LIMIT_EXCEEDED(HttpStatus.BAD_REQUEST, "리그는 최대 5개까지 만들 수 있습니다."),
    // 공개 리그 바로 참가(T4-5): 비공개 리그는 초대 코드로만
    LEAGUE_NOT_PUBLIC(HttpStatus.FORBIDDEN, "공개 리그가 아닙니다. 초대 코드로 참가해 주세요."),
    // 리그 나가기(T4-5): 리그장은 나갈 수 없고 리그를 삭제해야 한다
    OWNER_CANNOT_LEAVE(HttpStatus.BAD_REQUEST, "리그장은 리그를 나갈 수 없습니다. 다른 멤버에게 리그장을 넘기거나 리그를 삭제해 주세요."),
    // 참가 신청(T4-6): "승인 후 참가" 공개 리그
    JOIN_APPROVAL_REQUIRED(HttpStatus.FORBIDDEN, "승인이 필요한 리그입니다. 참가 신청을 해 주세요."),
    JOIN_REQUEST_NOT_NEEDED(HttpStatus.BAD_REQUEST, "바로 참가할 수 있는 리그입니다. 참가하기를 눌러 주세요."),
    ALREADY_REQUESTED(HttpStatus.CONFLICT, "이미 참가 신청한 리그입니다."),
    JOIN_REQUEST_NOT_FOUND(HttpStatus.NOT_FOUND, "참가 신청을 찾을 수 없습니다."),
    // 멤버 내보내기(T4-7): 리그장 자신은 내보낼 수 없다
    CANNOT_KICK_OWNER(HttpStatus.BAD_REQUEST, "리그장은 내보낼 수 없습니다."),
    MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "이 리그의 멤버가 아닙니다."),
    // 리그장 넘기기(T4-9)
    ALREADY_OWNER(HttpStatus.BAD_REQUEST, "이미 리그장입니다. 다른 멤버를 골라 주세요."),
    TRANSFER_TARGET_LEAGUE_LIMIT(HttpStatus.BAD_REQUEST, "받는 유저가 이미 리그를 5개 가지고 있습니다."),
    // 차단(T4-11): 차단된 사람에게는 차단 사실을 직접 말하지 않는다 (사용자 결정)
    BANNED_FROM_LEAGUE(HttpStatus.FORBIDDEN, "이 리그에는 참가할 수 없습니다."),
    BAN_NOT_FOUND(HttpStatus.NOT_FOUND, "차단 기록을 찾을 수 없습니다."),
    // 지난 기록(T4-13): 아직 확정된 주가 없거나, 그 주가 확정되지 않았다
    WEEKLY_RESULT_NOT_FOUND(HttpStatus.NOT_FOUND, "확정된 지난 기록이 없습니다."),

    // 플레이어
    LEAGUE_PLAYER_LIMIT_EXCEEDED(HttpStatus.BAD_REQUEST, "리그에는 최대 20명까지 등록할 수 있습니다."),
    PLAYER_ALREADY_REGISTERED(HttpStatus.CONFLICT, "이미 등록된 플레이어입니다."),
    PLAYER_NOT_IN_LEAGUE(HttpStatus.NOT_FOUND, "이 리그에 등록되지 않은 플레이어입니다."),
    // 사용자별 등록 호출 제한 (T4-2). Riot 쪽 한도에 걸린 RIOT_RATE_LIMITED(503)와는 다르다
    REGISTER_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "등록 요청이 너무 많습니다. 1분 후 다시 시도해 주세요."),

    // Riot API
    RIOT_ACCOUNT_NOT_FOUND(HttpStatus.NOT_FOUND, "Riot 계정을 찾을 수 없습니다."),
    RIOT_RATE_LIMITED(HttpStatus.SERVICE_UNAVAILABLE, "잠시 후 다시 시도해 주세요."),
    RIOT_API_KEY_INVALID(HttpStatus.INTERNAL_SERVER_ERROR, "서버 설정 오류입니다."),
    RIOT_API_ERROR(HttpStatus.BAD_GATEWAY, "Riot 서버와 통신 중 오류가 발생했습니다.");

    private final HttpStatus status;
    private final String message;
}
