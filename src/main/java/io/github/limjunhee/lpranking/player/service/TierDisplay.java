package io.github.limjunhee.lpranking.player.service;

import io.github.limjunhee.lpranking.player.entity.Division;
import io.github.limjunhee.lpranking.player.entity.Tier;

/**
 * 화면에 보여 줄 티어 글자 (명세 §8.4 tierDisplay). 주간 랭킹(T3-1)과 점수 이력(T3-2)이 같은 형식을 쓰도록 한 곳에서 만든다.
 *
 * - 디비전 있는 티어: "골드 2 50LP"
 * - 마스터 이상: "마스터 120LP" (디비전이 없다)
 * - 솔로랭크 기록이 없거나 지금 배치 중: "배치 전"
 * - 등록하고 아직 한 번도 수집되지 않음: "수집 중…"
 */
public final class TierDisplay {

    public static final String UNRANKED = "배치 전";

    /** 등록하고 아직 한 번도 수집되지 않음 (랭킹 PENDING) */
    public static final String PENDING = "수집 중…";

    private TierDisplay() {
    }

    public static String of(Tier tier, Division division, int lp) {
        if (tier.hasDivision()) {
            return tier.getDisplayName() + " " + division.getDisplayNumber() + " " + lp + "LP";
        }
        return tier.getDisplayName() + " " + lp + "LP";
    }
}
