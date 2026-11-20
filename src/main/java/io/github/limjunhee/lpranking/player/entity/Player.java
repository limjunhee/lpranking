package io.github.limjunhee.lpranking.player.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Riot 계정 하나 (명세 §6.4). 리그와 따로 둔다.
 * 같은 사람을 여러 리그에 등록해도 Player는 하나이고, 리그 등록 기록(LeaguePlayer)만 여러 개 생긴다.
 * 그래서 랭크 수집(T2)도 플레이어마다 한 번만 하면 된다 (중복 수집 방지, 명세 §11).
 *
 * - puuid: Riot 계정의 고유 id. UNIQUE(uk_players_puuid)로 같은 계정이 두 번 저장되지 않게 DB에서도 막는다.
 *   API 키마다 값이 다르므로, 키를 바꾸면 gameName·tagLine으로 다시 조회한다 (명세 §7.5).
 * - lastFetchedAt: 마지막으로 랭크를 수집한 시각. 수집기(T2-2)가 채운다.
 */
@Entity
@Table(name = "players", uniqueConstraints = @UniqueConstraint(name = "uk_players_puuid", columnNames = "puuid"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Player {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 78)
    private String puuid;

    @Column(name = "game_name", nullable = false, length = 50)
    private String gameName;

    @Column(name = "tag_line", nullable = false, length = 10)
    private String tagLine;

    @Column(name = "last_fetched_at")
    private LocalDateTime lastFetchedAt;

    private Player(String puuid, String gameName, String tagLine) {
        this.puuid = puuid;
        this.gameName = gameName;
        this.tagLine = tagLine;
    }

    public static Player create(String puuid, String gameName, String tagLine) {
        return new Player(puuid, gameName, tagLine);
    }

    /**
     * Riot ID(게임 이름·태그)가 바뀌었으면 갱신한다. 같은 PUUID면 같은 계정이다 (명세 §8.3).
     * 이름은 바꿀 수 있지만 PUUID는 바뀌지 않으므로, 등록할 때마다 Riot이 알려 준 최신 이름으로 맞춘다.
     */
    public void updateRiotId(String gameName, String tagLine) {
        this.gameName = gameName;
        this.tagLine = tagLine;
    }

    /**
     * API 키를 바꾼 뒤 새 키 기준 PUUID로 바꾼다 (PUUID 재조회, 명세 §7.5).
     * PUUID는 API 키(앱)마다 다르게 암호화되어 나오므로, 키를 바꾸면 저장된 값이 새 키에서 통하지 않는다.
     * 표시 이름도 Riot이 돌려준 정확한 표기로 맞춘다.
     */
    public void refreshPuuid(String puuid, String gameName, String tagLine) {
        this.puuid = puuid;
        updateRiotId(gameName, tagLine);
    }

    /** 저장된 값과 Riot 응답이 모두 같은지 (PUUID 재조회 때 바뀐 게 없는지 판단) */
    public boolean hasSameAccount(String puuid, String gameName, String tagLine) {
        return this.puuid.equals(puuid) && this.gameName.equals(gameName) && this.tagLine.equals(tagLine);
    }

    /**
     * 수집기가 Riot에서 랭크를 확인한 시각을 남긴다 (명세 §7.3).
     * 값이 그대로여도, 솔로랭크 기록이 없어도(배치 전) 조회에 성공했으면 갱신한다. "마지막으로 확인한 시각"이다.
     */
    public void markFetched(LocalDateTime fetchedAt) {
        this.lastFetchedAt = fetchedAt;
    }

    /** 화면 표시용 Riot ID. 예: "Hide on bush#KR1" */
    public String getRiotId() {
        return gameName + "#" + tagLine;
    }
}
