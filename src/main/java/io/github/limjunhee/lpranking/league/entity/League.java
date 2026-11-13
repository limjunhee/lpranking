package io.github.limjunhee.lpranking.league.entity;

import io.github.limjunhee.lpranking.global.entity.BaseTimeEntity;
import io.github.limjunhee.lpranking.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * 리그 (명세 §6.2).
 * - 초대 코드 UNIQUE 제약에 이름(uk_leagues_invite_code)을 붙여서, 로그에서 어떤 제약이 걸렸는지 바로 알 수 있게 했다.
 * - discordWebhookUrl은 확장 기능(디스코드 알림)용이다. 웹훅 주소를 알면 누구나 그 채널에 글을 쓸 수 있으므로
 *   어떤 응답에도 넣지 않는다.
 */
@Entity
@Table(name = "leagues", uniqueConstraints = @UniqueConstraint(name = "uk_leagues_invite_code", columnNames = "invite_code"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class League extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String name;

    @Column(name = "invite_code", nullable = false, length = 8)
    private String inviteCode;

    /** 리그장. LAZY: 리그를 조회할 때마다 회원 정보까지 가져오지 않게 (명세 §3) */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @Column(name = "discord_webhook_url", length = 255)
    private String discordWebhookUrl;

    private League(String name, String inviteCode, User owner) {
        this.name = name;
        this.inviteCode = inviteCode;
        this.owner = owner;
    }

    public static League create(String name, String inviteCode, User owner) {
        return new League(name, inviteCode, owner);
    }

    /**
     * 이 회원이 리그장인지.
     * owner는 LAZY 프록시지만 getId()는 프록시가 이미 가진 id를 돌려주므로 회원 조회 쿼리가 나가지 않는다.
     */
    public boolean isOwnedBy(Long userId) {
        return owner.getId().equals(userId);
    }
}
