package io.github.limjunhee.lpranking.league.entity;

import io.github.limjunhee.lpranking.global.entity.BaseTimeEntity;
import io.github.limjunhee.lpranking.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * 리그 (명세 §6.2).
 * - 초대 코드 UNIQUE 제약에 이름(uk_leagues_invite_code)을 붙여서, 로그에서 어떤 제약이 걸렸는지 바로 알 수 있게 했다.
 * - discordWebhookUrl은 확장 기능(디스코드 알림)용이다. 웹훅 주소를 알면 누구나 그 채널에 글을 쓸 수 있으므로
 *   어떤 응답에도 넣지 않는다.
 * - rankingMode·visibility(T4-4): 운영 DB는 ddl-auto=update로 칸이 추가되므로, 이미 있는 리그에 값이 채워지도록
 *   DB 기본값(default)을 같이 준다. 기본값 없이 NOT NULL 칸을 추가하면 기존 행에 빈 문자열이 들어가 읽을 때 오류가 난다.
 *   MySQL enum 대신 varchar로 둔 이유: ddl-auto=update는 나중에 enum 값을 추가해도 칸 정의를 고치지 않는다.
 * - joinPolicy(T4-6): 공개 리그의 참가 방식. 같은 이유로 DB 기본값('OPEN')과 varchar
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

    /** 랭킹 방식 (T4-4). 기존 리그는 DB 기본값으로 WEEKLY_GAIN */
    @Enumerated(EnumType.STRING)
    @Column(name = "ranking_mode", nullable = false, length = 20,
            columnDefinition = "varchar(20) default 'WEEKLY_GAIN' not null")
    private RankingMode rankingMode = RankingMode.WEEKLY_GAIN;

    /** 공개 여부 (T4-4). 기존 리그는 DB 기본값으로 PRIVATE */
    @Enumerated(EnumType.STRING)
    @Column(name = "visibility", nullable = false, length = 20,
            columnDefinition = "varchar(20) default 'PRIVATE' not null")
    private LeagueVisibility visibility = LeagueVisibility.PRIVATE;

    /** 공개 리그의 참가 방식 (T4-6). 기존 리그는 DB 기본값으로 OPEN(바로 참가) */
    @Enumerated(EnumType.STRING)
    @Column(name = "join_policy", nullable = false, length = 20,
            columnDefinition = "varchar(20) default 'OPEN' not null")
    private JoinPolicy joinPolicy = JoinPolicy.OPEN;

    private League(String name, String inviteCode, User owner, RankingMode rankingMode, LeagueVisibility visibility,
            JoinPolicy joinPolicy) {
        this.name = name;
        this.inviteCode = inviteCode;
        this.owner = owner;
        this.rankingMode = rankingMode;
        this.visibility = visibility;
        this.joinPolicy = joinPolicy;
    }

    /** 기본 설정(주간 상승량, 비공개, 바로 참가)으로 만든다 */
    public static League create(String name, String inviteCode, User owner) {
        return new League(name, inviteCode, owner, RankingMode.WEEKLY_GAIN, LeagueVisibility.PRIVATE, JoinPolicy.OPEN);
    }

    public static League create(String name, String inviteCode, User owner,
            RankingMode rankingMode, LeagueVisibility visibility) {
        return new League(name, inviteCode, owner, rankingMode, visibility, JoinPolicy.OPEN);
    }

    public static League create(String name, String inviteCode, User owner,
            RankingMode rankingMode, LeagueVisibility visibility, JoinPolicy joinPolicy) {
        return new League(name, inviteCode, owner, rankingMode, visibility, joinPolicy);
    }

    /** 리그 설정 변경 (T4-4·T4-6, 리그장만. 권한은 서비스가 확인한다) */
    public void updateSettings(String name, RankingMode rankingMode, LeagueVisibility visibility, JoinPolicy joinPolicy) {
        this.name = name;
        this.rankingMode = rankingMode;
        this.visibility = visibility;
        this.joinPolicy = joinPolicy;
    }

    public boolean isPublic() {
        return visibility == LeagueVisibility.PUBLIC;
    }

    /** 공개이면서 승인 후 참가인 리그 (T4-6). 이 리그는 "참가하기" 대신 "참가 신청" */
    public boolean requiresApproval() {
        return isPublic() && joinPolicy == JoinPolicy.APPROVAL;
    }

    /**
     * 이 회원이 리그장인지.
     * owner는 LAZY 프록시지만 getId()는 프록시가 이미 가진 id를 돌려주므로 회원 조회 쿼리가 나가지 않는다.
     */
    public boolean isOwnedBy(Long userId) {
        return owner.getId().equals(userId);
    }

    /** 초대 코드 새로 만들기 (T4-12). 겹치지 않는 코드인지는 서비스가 먼저 확인한다. 예전 코드는 기록하지 않는다 */
    public void changeInviteCode(String newInviteCode) {
        this.inviteCode = newInviteCode;
    }

    /** 리그장 넘기기 (T4-9). 받는 사람이 멤버인지, 리그 수 제한은 서비스가 먼저 확인한다 */
    public void transferOwnership(User newOwner) {
        this.owner = newOwner;
    }
}
