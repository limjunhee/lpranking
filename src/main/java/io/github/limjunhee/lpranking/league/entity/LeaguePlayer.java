package io.github.limjunhee.lpranking.league.entity;

import java.time.LocalDateTime;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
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
 * 리그에 등록된 플레이어 (명세 §6.5). 리그(League)와 Riot 계정(Player)을 잇는 연결 테이블이다.
 * - UNIQUE(league_id, player_id): 같은 플레이어가 같은 리그에 두 번 등록되지 않게 DB에서도 막는다.
 * - addedBy: 이 플레이어를 등록한 회원.
 * - 등록 시각은 명세서 이름대로 addedAt(added_at)으로 두려고, LeagueUser처럼 @CreatedDate를 직접 붙였다.
 */
@Entity
@Table(name = "league_players",
        uniqueConstraints = @UniqueConstraint(name = "uk_league_players_league_player", columnNames = {"league_id", "player_id"}))
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LeaguePlayer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "league_id", nullable = false)
    private League league;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "player_id", nullable = false)
    private Player player;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "added_by", nullable = false)
    private User addedBy;

    @CreatedDate
    @Column(name = "added_at", nullable = false, updatable = false)
    private LocalDateTime addedAt;

    private LeaguePlayer(League league, Player player, User addedBy) {
        this.league = league;
        this.player = player;
        this.addedBy = addedBy;
    }

    public static LeaguePlayer of(League league, Player player, User addedBy) {
        return new LeaguePlayer(league, player, addedBy);
    }
}
