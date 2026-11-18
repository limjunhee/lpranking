package io.github.limjunhee.lpranking.player.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.limjunhee.lpranking.player.entity.Division;
import io.github.limjunhee.lpranking.player.entity.Tier;

/**
 * 절대 점수 계산 테스트 (명세 §7.1). Spring과 DB 없이 객체를 직접 만드는 단위 테스트다.
 * §7.1의 필수 단위 테스트: 예시 5개 + 승급 경계(골드 1 99LP → 플래티넘 4 0LP는 1점 차이) + 마스터 진입 경계.
 */
class ScoreCalculatorTest {

    private final ScoreCalculator calculator = new ScoreCalculator();

    // ===== 명세서 예시 (필수) =====

    @ParameterizedTest(name = "{0} {1} {2}LP → {3}점", quoteTextArguments = false)
    @CsvSource({
            "IRON,        IV, 0,    0",
            "GOLD,        II, 50,   1450",
            "DIAMOND,     I,  99,   2799",
            "MASTER,      ,   0,    2800",
            "CHALLENGER,  ,   1200, 4000"
    })
    @DisplayName("명세서 §7.1 예시: 아이언 4 0LP=0, 골드 2 50LP=1450, 다이아 1 99LP=2799, 마스터 0LP=2800, 챌린저 1200LP=4000")
    void specExamples(Tier tier, Division division, int lp, int expected) {
        assertThat(calculator.calculate(tier, division, lp)).isEqualTo(expected);
    }

    // ===== 경계 (필수) =====

    @Test
    @DisplayName("승급 경계: 골드 1 99LP → 플래티넘 4 0LP는 LP가 줄어 보여도 점수는 딱 1 오른다")
    void promotionBoundary() {
        int gold1 = calculator.calculate(Tier.GOLD, Division.I, 99);
        int platinum4 = calculator.calculate(Tier.PLATINUM, Division.IV, 0);

        assertThat(gold1).isEqualTo(1599);
        assertThat(platinum4).isEqualTo(1600);
        assertThat(platinum4 - gold1).isEqualTo(1);
    }

    @Test
    @DisplayName("마스터 진입 경계: 다이아 1 99LP(2799) → 마스터 0LP(2800)는 점수가 딱 1 오른다")
    void masterEntryBoundary() {
        int diamond1 = calculator.calculate(Tier.DIAMOND, Division.I, 99);
        int master = calculator.calculate(Tier.MASTER, null, 0);

        assertThat(master - diamond1).isEqualTo(1);
    }

    @ParameterizedTest(name = "{0} 1 99LP → 다음 티어 4 0LP")
    @EnumSource(value = Tier.class, names = {"IRON", "BRONZE", "SILVER", "GOLD", "PLATINUM", "EMERALD"})
    @DisplayName("모든 티어 승급 경계에서 점수가 딱 1 오른다 (점수에 빈칸이나 겹침이 없다)")
    void everyTierBoundary(Tier tier) {
        Tier next = Tier.values()[tier.ordinal() + 1];

        int top = calculator.calculate(tier, Division.I, 99);
        int nextBottom = calculator.calculate(next, Division.IV, 0);

        assertThat(nextBottom - top).isEqualTo(1);
    }

    @Test
    @DisplayName("디비전 경계: 골드 3 99LP → 골드 2 0LP도 딱 1 오른다")
    void divisionBoundary() {
        assertThat(calculator.calculate(Tier.GOLD, Division.II, 0)
                - calculator.calculate(Tier.GOLD, Division.III, 99)).isEqualTo(1);
    }

    // ===== 마스터 이상 =====

    @Test
    @DisplayName("마스터 이상은 LP가 이어지므로 티어와 상관없이 2800 + LP다")
    void apexTiersShareLp() {
        assertThat(calculator.calculate(Tier.MASTER, null, 300)).isEqualTo(3100);
        assertThat(calculator.calculate(Tier.GRANDMASTER, null, 300)).isEqualTo(3100);
        assertThat(calculator.calculate(Tier.CHALLENGER, null, 300)).isEqualTo(3100);
    }

    @Test
    @DisplayName("마스터 이상에 디비전이 들어와도(Riot은 \"I\"를 줌) 무시한다")
    void apexTierIgnoresDivision() {
        assertThat(calculator.calculate(Tier.MASTER, Division.I, 50))
                .isEqualTo(calculator.calculate(Tier.MASTER, null, 50));
    }

    // ===== 잘못된 입력 =====

    @Test
    @DisplayName("디비전이 필요한 티어(다이아 이하)에 디비전이 없으면 예외")
    void missingDivision() {
        assertThatThrownBy(() -> calculator.calculate(Tier.GOLD, null, 50))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("GOLD");
    }

    @Test
    @DisplayName("LP가 음수이거나 티어가 없으면 예외")
    void invalidLpOrTier() {
        assertThatThrownBy(() -> calculator.calculate(Tier.GOLD, Division.II, -1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculator.calculate(Tier.MASTER, null, -1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculator.calculate(null, Division.II, 50))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ===== enum =====

    @Test
    @DisplayName("디비전이 있는 티어는 아이언~다이아몬드, 없는 티어는 마스터~챌린저")
    void tierHasDivision() {
        assertThat(Arrays.stream(Tier.values()).filter(Tier::hasDivision))
                .containsExactly(Tier.IRON, Tier.BRONZE, Tier.SILVER, Tier.GOLD,
                        Tier.PLATINUM, Tier.EMERALD, Tier.DIAMOND);
    }

    @Test
    @DisplayName("디비전 점수: IV=0, III=100, II=200, I=300")
    void divisionScores() {
        assertThat(Arrays.stream(Division.values()).map(Division::getScore))
                .containsExactly(0, 100, 200, 300);
    }
}
