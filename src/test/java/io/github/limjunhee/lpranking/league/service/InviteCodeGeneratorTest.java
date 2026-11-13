package io.github.limjunhee.lpranking.league.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 초대 코드 생성기 단위 테스트 (명세 §6.2). Spring·DB 없이 생성기만 검증한다.
 */
class InviteCodeGeneratorTest {

    private final InviteCodeGenerator generator = new InviteCodeGenerator();

    @Test
    @DisplayName("초대 코드는 대문자와 숫자로만 된 8자리다")
    void format() {
        for (int i = 0; i < 1_000; i++) {
            assertThat(generator.generate()).matches("[A-Z0-9]{8}");
        }
    }

    @Test
    @DisplayName("여러 번 만들면 서로 다른 코드가 나온다 (고정값이나 같은 순서가 아님)")
    void notRepeated() {
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < 1_000; i++) {
            codes.add(generator.generate());
        }
        // 경우의 수가 약 2.8조라서 1,000개 중 겹칠 확률은 사실상 0이다
        assertThat(codes).hasSize(1_000);
    }
}
