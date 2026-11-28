package io.github.limjunhee.lpranking.league.entity;

import java.time.LocalDateTime;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import io.github.limjunhee.lpranking.user.entity.User;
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
 * 리그에 참가한 회원 (명세 §6.3). 회원(User)과 리그(League)를 잇는 연결 테이블이다.
 * - UNIQUE(league_id, user_id): 같은 회원이 같은 리그에 두 번 들어가지 않게 DB에서도 막는다.
 * - 참가 시각은 명세서 이름대로 joinedAt(joined_at)으로 두려고 BaseTimeEntity(createdAt)를 상속하지 않고
 *   같은 방식(@CreatedDate + AuditingEntityListener)을 이 클래스에 직접 붙였다.
 */
@Entity
@Table(name = "league_users",
        uniqueConstraints = @UniqueConstraint(name = "uk_league_users_league_user", columnNames = {"league_id", "user_id"}))
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LeagueUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "league_id", nullable = false)
    private League league;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private LeagueRole role;

    @CreatedDate
    @Column(name = "joined_at", nullable = false, updatable = false)
    private LocalDateTime joinedAt;

    private LeagueUser(League league, User user, LeagueRole role) {
        this.league = league;
        this.user = user;
        this.role = role;
    }

    /** 리그 생성 시 리그장은 OWNER로, 초대 코드로 참가한 회원은 MEMBER로 등록한다. */
    public static LeagueUser of(League league, User user, LeagueRole role) {
        return new LeagueUser(league, user, role);
    }

    /** 리그장 넘기기(T4-9): 리그의 owner와 함께 두 사람의 역할도 바꿔 데이터가 어긋나지 않게 한다 */
    public void changeRole(LeagueRole role) {
        this.role = role;
    }
}
