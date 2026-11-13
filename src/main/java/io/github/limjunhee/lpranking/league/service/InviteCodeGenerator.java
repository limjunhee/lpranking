package io.github.limjunhee.lpranking.league.service;

import java.security.SecureRandom;

import org.springframework.stereotype.Component;

/**
 * 리그 초대 코드 생성기 (명세 §6.2): 대문자 + 숫자 8자리.
 *
 * - SecureRandom을 쓰는 이유: 초대 코드는 "알면 리그에 들어올 수 있는 열쇠"다.
 *   java.util.Random은 앞에서 나온 값으로 다음 값을 예측할 수 있어서, 코드 몇 개를 보면 남의 코드를 맞힐 수 있다.
 * - 경우의 수: 36^8 ≈ 2.8조. 중복 확인과 재생성은 LeagueService가 맡는다.
 * - 별도 클래스로 둔 이유: 테스트에서 "같은 코드가 계속 나오는 상황"을 가짜 생성기로 만들어 재시도 로직을 검증하기 위해.
 */
@Component
public class InviteCodeGenerator {

    static final int CODE_LENGTH = 8;
    private static final String CHARACTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";

    // SecureRandom은 스레드 안전하므로 하나를 만들어 계속 쓴다
    private final SecureRandom random = new SecureRandom();

    public String generate() {
        StringBuilder code = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(CHARACTERS.charAt(random.nextInt(CHARACTERS.length())));
        }
        return code.toString();
    }
}
