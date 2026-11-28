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
 * 리그 차단 (T4-11). 리그장이 멤버를 내보내면서 차단하면 남는다.
 * - 차단된 회원은 초대 코드·바로 참가·참가 신청 모두 거절된다(403 BANNED_FROM_LEAGUE). 리그장이 풀면 행을 지운다
 * - 리그에 붙어 있으므로 리그장이 바뀌어도(T4-9) 그대로다. 리그를 지우면 함께 지운다
 * - UNIQUE(league_id, user_id): 같은 사람을 두 번 차단해도 한 줄
 */
@Entity
@Table(name = "league_bans",
        uniqueConstraints = @UniqueConstraint(name = "uk_league_bans_league_user", columnNames = {"league_id", "user_id"}))
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LeagueBan {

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
    @Column(name = "banned_at", nullable = false, updatable = false)
    private LocalDateTime bannedAt;

    private LeagueBan(League league, User user) {
        this.league = league;
        this.user = user;
    }

    public static LeagueBan of(League league, User user) {
        return new LeagueBan(league, user);
    }
}
