package io.github.limjunhee.lpranking.ranking.entity;

import io.github.limjunhee.lpranking.player.entity.Division;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.entity.Tier;
import io.github.limjunhee.lpranking.ranking.dto.RankingEntryResponse;
import io.github.limjunhee.lpranking.ranking.dto.RankingStatus;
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
 * 확정된 주 결과의 한 줄 (T4-13). 그 주 순위표를 그대로 옮겨 둔다.
 * - riotId·addedByNickname·티어는 "확정할 때의 글자 그대로" 저장한다. 나중에 Riot ID가 바뀌거나 플레이어가 리그에서
 *   지워져도 지난 기록은 바뀌지 않는다
 * - player는 명예의 전당(T4-14)에서 같은 플레이어를 묶을 때 쓴다(Riot ID가 바뀌어도 같은 사람)
 * - position: 표의 줄 순서(1부터). rank는 순위가 있는 줄만(배치 전은 null)
 */
@Entity
@Table(name = "weekly_result_entries",
        indexes = @Index(name = "idx_weekly_result_entries_result", columnList = "weekly_result_id, position"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WeeklyResultEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "weekly_result_id", nullable = false)
    private WeeklyResult weeklyResult;

    @Column(nullable = false)
    private int position;

    @Column(name = "player_rank")
    private Integer rank;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "player_id", nullable = false)
    private Player player;

    @Column(name = "riot_id", nullable = false, length = 70)
    private String riotId;

    @Column(name = "added_by_nickname", length = 20)
    private String addedByNickname;

    // 열거형 칸은 모두 MySQL enum이 아닌 varchar (ddl-auto=update가 enum 값 추가를 반영하지 않으므로, T4-4와 같은 이유)
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "varchar(20)")
    private RankingStatus status;

    @Enumerated(EnumType.STRING)
    @Column(length = 15, columnDefinition = "varchar(15)")
    private Tier tier;

    @Enumerated(EnumType.STRING)
    @Column(length = 5, columnDefinition = "varchar(5)")
    private Division division;

    private Integer lp;

    private Integer score;

    @Column(name = "weekly_delta")
    private Integer weeklyDelta;

    private WeeklyResultEntry(WeeklyResult weeklyResult, int position, Player player, RankingEntryResponse entry) {
        this.weeklyResult = weeklyResult;
        this.position = position;
        this.rank = entry.rank();
        this.player = player;
        this.riotId = entry.riotId();
        this.addedByNickname = entry.addedByNickname();
        this.status = entry.status();
        this.tier = entry.tier();
        this.division = entry.division();
        this.lp = entry.lp();
        this.score = entry.score();
        this.weeklyDelta = entry.weeklyDelta();
    }

    /** 그 주 순위표의 한 줄(RankingService.rankWeek 결과)을 그대로 옮긴다 */
    public static WeeklyResultEntry of(WeeklyResult weeklyResult, int position, Player player, RankingEntryResponse entry) {
        return new WeeklyResultEntry(weeklyResult, position, player, entry);
    }
}
