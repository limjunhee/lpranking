package io.github.limjunhee.lpranking.player.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.github.limjunhee.lpranking.player.entity.Division;
import io.github.limjunhee.lpranking.player.entity.Tier;

/** 티어 표시 글자 테스트 (명세 §8.4 tierDisplay) */
class TierDisplayTest {

    @Test
    @DisplayName("디비전 있는 티어는 \"티어 숫자 LP\": 골드 2 50LP, 아이언 4 0LP, 다이아몬드 1 99LP")
    void withDivision() {
        assertThat(TierDisplay.of(Tier.GOLD, Division.II, 50)).isEqualTo("골드 2 50LP");
        assertThat(TierDisplay.of(Tier.IRON, Division.IV, 0)).isEqualTo("아이언 4 0LP");
        assertThat(TierDisplay.of(Tier.DIAMOND, Division.I, 99)).isEqualTo("다이아몬드 1 99LP");
        assertThat(TierDisplay.of(Tier.EMERALD, Division.III, 7)).isEqualTo("에메랄드 3 7LP");
    }

    @Test
    @DisplayName("마스터 이상은 디비전 없이 \"티어 LP\" (디비전이 들어와도 무시)")
    void apexTier() {
        assertThat(TierDisplay.of(Tier.MASTER, null, 120)).isEqualTo("마스터 120LP");
        assertThat(TierDisplay.of(Tier.GRANDMASTER, Division.I, 500)).isEqualTo("그랜드마스터 500LP");
        assertThat(TierDisplay.of(Tier.CHALLENGER, null, 1200)).isEqualTo("챌린저 1200LP");
    }

    @Test
    @DisplayName("모든 티어에 한글 이름이 있다")
    void allTiersHaveDisplayName() {
        for (Tier tier : Tier.values()) {
            assertThat(tier.getDisplayName()).isNotBlank();
        }
    }
}
