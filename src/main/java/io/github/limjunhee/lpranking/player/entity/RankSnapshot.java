package io.github.limjunhee.lpranking.player.entity;

import java.time.LocalDateTime;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 랭크 스냅샷 (명세 §6.6): "이 시각에 이 플레이어의 솔로랭크는 이랬다"는 기록 한 줄.
 * 수집기는 값이 바뀌었을 때만 새 줄을 남긴다 (§7.3). 주간 랭킹(T3-1)은 이 기록으로 상승량을 계산한다.
 *
 * - INDEX(player_id, captured_at): "이 플레이어의 가장 최근 기록", "이번 주 월요일 직전 기록"을 빨리 찾기 위해
 * - division: 마스터 이상은 의미가 없으므로 null로 저장한다. Riot은 "I"를 주지만 create()에서 버린다
 * - score: ScoreCalculator로 구한 절대 점수 (§7.1). 랭킹 계산 때마다 다시 계산하지 않게 같이 저장한다
 * - capturedAt: 자동(@CreatedDate)으로 채우지 않고 만드는 쪽이 넘긴다.
 *   랭킹 테스트(T3-1)에서 "지난주 월요일 기록" 같은 과거 스냅샷을 직접 만들어야 하기 때문이다
 */
@Entity
@Table(name = "rank_snapshots",
        indexes = @Index(name = "idx_rank_snapshots_player_captured", columnList = "player_id, captured_at"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RankSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "player_id", nullable = false)
    private Player player;

    @Enumerated(EnumType.STRING)
    @Column(name = "queue_type", nullable = false, length = 20)
    private QueueType queueType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Tier tier;

    @Enumerated(EnumType.STRING)
    @Column(length = 5)
    private Division division;

    @Column(nullable = false)
    private int lp;

    @Column(nullable = false)
    private int wins;

    @Column(nullable = false)
    private int losses;

    @Column(nullable = false)
    private int score;

    @Column(name = "captured_at", nullable = false)
    private LocalDateTime capturedAt;

    private RankSnapshot(Player player, QueueType queueType, Tier tier, Division division,
            int lp, int wins, int losses, int score, LocalDateTime capturedAt) {
        this.player = player;
        this.queueType = queueType;
        this.tier = tier;
        this.division = division;
        this.lp = lp;
        this.wins = wins;
        this.losses = losses;
        this.score = score;
        this.capturedAt = capturedAt;
    }

    /** 솔로랭크 스냅샷을 만든다. 마스터 이상이면 디비전은 null로 바꿔 저장한다 (명세 §6.6) */
    public static RankSnapshot soloRank(Player player, Tier tier, Division division,
            int lp, int wins, int losses, int score, LocalDateTime capturedAt) {
        return new RankSnapshot(player, QueueType.RANKED_SOLO_5x5, tier, tier.hasDivision() ? division : null,
                lp, wins, losses, score, capturedAt);
    }

    /**
     * 이 기록과 랭크가 같은지: 티어·디비전·LP·승·패가 모두 같으면 true (명세 §7.3 "모두 같으면 저장하지 않음").
     * 점수는 이 값들로 계산되므로 따로 비교하지 않는다. 마스터 이상은 디비전을 null로 맞춰서 비교한다.
     */
    public boolean hasSameRank(Tier tier, Division division, int lp, int wins, int losses) {
        Division normalized = tier.hasDivision() ? division : null;
        return this.tier == tier
                && Objects.equals(this.division, normalized)
                && this.lp == lp
                && this.wins == wins
                && this.losses == losses;
    }
}
