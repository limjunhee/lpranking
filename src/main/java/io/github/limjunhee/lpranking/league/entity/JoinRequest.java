package io.github.limjunhee.lpranking.league.entity;

import java.time.LocalDateTime;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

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
 * 공개 리그 참가 신청 (T4-6, "승인 후 참가" 리그). 아직 처리되지 않은 신청만 남긴다.
 * - 승인하면 LeagueUser를 만들고 이 신청을 지운다. 거절·취소해도 지운다(기록을 남기지 않아 다시 신청할 수 있음, 사용자 결정)
 * - UNIQUE(league_id, user_id): 같은 사람이 같은 리그에 신청을 두 개 남기지 않게 DB에서도 막는다
 * - requestedAt: LeagueUser.joinedAt과 같은 방식(@CreatedDate)
 */
@Entity
@Table(name = "league_join_requests",
        uniqueConstraints = @UniqueConstraint(name = "uk_league_join_requests_league_user",
                columnNames = {"league_id", "user_id"}))
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class JoinRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "league_id", nullable = false)
    private League league;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @CreatedDate
    @Column(name = "requested_at", nullable = false, updatable = false)
    private LocalDateTime requestedAt;

    private JoinRequest(League league, User user) {
        this.league = league;
        this.user = user;
    }

    public static JoinRequest of(League league, User user) {
        return new JoinRequest(league, user);
    }
}
