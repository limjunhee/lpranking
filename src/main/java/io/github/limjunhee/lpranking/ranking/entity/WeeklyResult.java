package io.github.limjunhee.lpranking.ranking.entity;

import java.time.LocalDateTime;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.entity.RankingMode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 확정된 주 결과 (T4-13). 리그 하나의 한 주(월 00:00 ~ 다음 월 00:00)에 하나.
 * - 순위표 줄은 WeeklyResultEntry에 따로 저장한다(플레이어가 없던 주도 이 행은 남겨 "확정됨"을 표시)
 * - UNIQUE(league_id, week_start): 같은 주를 두 번 확정하지 않게 DB에서도 막는다(스케줄러와 서버 시작 채우기가 겹쳐도 하나)
 * - rankingMode: 확정할 때의 리그 랭킹 방식. 나중에 방식을 바꿔도 지난 기록의 순서는 그대로다
 */
@Entity
@Table(name = "weekly_results",
        uniqueConstraints = @UniqueConstraint(name = "uk_weekly_results_league_week", columnNames = {"league_id", "week_start"}))
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WeeklyResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "league_id", nullable = false)
    private League league;

    /** 그 주 월요일 00:00 (한국 시간) */
    @Column(name = "week_start", nullable = false)
    private LocalDateTime weekStart;

    // MySQL enum이 아닌 varchar: ddl-auto=update는 enum 값 추가를 반영하지 않는다 (T4-4와 같은 이유)
    @Enumerated(EnumType.STRING)
    @Column(name = "ranking_mode", nullable = false, length = 20, columnDefinition = "varchar(20)")
    private RankingMode rankingMode;

    @CreatedDate
    @Column(name = "finalized_at", nullable = false, updatable = false)
    private LocalDateTime finalizedAt;

    private WeeklyResult(League league, LocalDateTime weekStart, RankingMode rankingMode) {
        this.league = league;
        this.weekStart = weekStart;
        this.rankingMode = rankingMode;
    }

    public static WeeklyResult of(League league, LocalDateTime weekStart, RankingMode rankingMode) {
        return new WeeklyResult(league, weekStart, rankingMode);
    }
}
