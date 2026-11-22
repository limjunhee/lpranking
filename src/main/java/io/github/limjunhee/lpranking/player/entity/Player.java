package io.github.limjunhee.lpranking.player.entity;

import java.text.Collator;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.Locale;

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
 * - soloRanked: 마지막 수집 때 솔로랭크가 있었는지 (T3-1). 수집기가 채운다. null은 아직 확인 전.
 *   수집기는 솔로랭크가 없으면 스냅샷을 남기지 않으므로, 시즌 초기화로 다시 배치 중인 사람은 스냅샷만 보면
 *   지난 시즌 랭크로 보인다. 이 값으로 "지금은 배치 전"을 구분해 주간 랭킹에서 UNRANKED로 보여 준다.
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

    @Column(name = "solo_ranked")
    private Boolean soloRanked;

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
     * 수집기가 Riot에서 랭크를 확인한 시각과, 그때 솔로랭크가 있었는지를 남긴다 (명세 §7.3, T3-1).
     * 값이 그대로여도, 솔로랭크 기록이 없어도(배치 전) 조회에 성공했으면 갱신한다. "마지막으로 확인한 시각"이다.
     */
    public void markFetched(LocalDateTime fetchedAt, boolean soloRanked) {
        this.lastFetchedAt = fetchedAt;
        this.soloRanked = soloRanked;
    }

    /**
     * 마지막 수집에서 솔로랭크가 없었는지 (시즌 초기화 후 배치 중 등).
     * 아직 확인하지 않은 플레이어(null)는 false: 스냅샷이 있으면 그 기록을 그대로 믿는다.
     */
    public boolean isCurrentlyUnranked() {
        return Boolean.FALSE.equals(soloRanked);
    }

    /** 화면 표시용 Riot ID. 예: "Hide on bush#KR1" */
    public String getRiotId() {
        return gameName + "#" + tagLine;
    }

    /**
     * 플레이어 이름순 정렬: Riot ID 이름순 (게임 이름 → 태그 → id). 리그 상세(T1-6)와 주간 랭킹(T3-1)이 같이 쓴다.
     * Collator(한국어): 영문은 대소문자 구분 없이 알파벳순(Apple, banana, Cherry), 한글은 가나다순으로 놓는다.
     * 그냥 문자열 비교(String.compareTo)를 쓰면 대문자가 모두 소문자보다 앞에 온다(Cherry가 apple보다 앞).
     * SECONDARY 강도: 대소문자만 다른 이름(Apple, apple)은 같은 이름으로 보고 태그로 순서를 정한다.
     * DB의 ORDER BY 대신 자바에서 정렬하는 이유: 결과가 DB 정렬 규칙(collation) 설정에 따라 달라지지 않게. 리그당 최대 20명이라 부담이 없다.
     * Collator는 여러 스레드가 함께 쓰기에 안전하지 않을 수 있어서, 정렬할 때마다 새로 만든다.
     */
    public static Comparator<Player> riotIdOrder() {
        Collator collator = Collator.getInstance(Locale.KOREAN);
        collator.setStrength(Collator.SECONDARY);
        return Comparator.comparing(Player::getGameName, collator)
                .thenComparing(Player::getTagLine, collator)
                .thenComparing(Player::getId);
    }
}
