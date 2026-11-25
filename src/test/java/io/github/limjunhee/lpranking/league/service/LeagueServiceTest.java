package io.github.limjunhee.lpranking.league.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateResponse;
import io.github.limjunhee.lpranking.league.dto.LeagueDetailResponse;
import io.github.limjunhee.lpranking.league.dto.LeagueJoinRequest;
import io.github.limjunhee.lpranking.league.dto.LeaguePlayerResponse;
import io.github.limjunhee.lpranking.league.dto.LeagueSettingsRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueSummaryResponse;
import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.entity.LeaguePlayer;
import io.github.limjunhee.lpranking.league.entity.LeagueRole;
import io.github.limjunhee.lpranking.league.entity.LeagueUser;
import io.github.limjunhee.lpranking.league.entity.LeagueVisibility;
import io.github.limjunhee.lpranking.league.entity.RankingMode;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueUserRepository;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.repository.PlayerRepository;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;
import jakarta.persistence.EntityManager;

/**
 * 리그 서비스 테스트 (명세 §8.2). 테스트 DB(lpranking_test)를 실제로 쓰고, 테스트마다 롤백한다.
 *
 * 초대 코드 참가 API는 T1-5라서, "일반 멤버" 상황은 LeagueUser를 MEMBER로 직접 저장해서 만든다.
 */
@SpringBootTest
@Transactional
class LeagueServiceTest {

    @Autowired
    private LeagueService leagueService;
    @Autowired
    private LeagueRepository leagueRepository;
    @Autowired
    private LeagueUserRepository leagueUserRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private LeaguePlayerRepository leaguePlayerRepository;
    @Autowired
    private PlayerRepository playerRepository;
    @Autowired
    private EntityManager entityManager;

    private User owner;
    private User member;
    private User outsider;

    @BeforeEach
    void setUp() {
        owner = saveUser("owner@example.com", "리그장");
        member = saveUser("member@example.com", "멤버");
        outsider = saveUser("outsider@example.com", "외부인");
    }

    private User saveUser(String email, String nickname) {
        // 리그 테스트에서는 비밀번호를 쓰지 않으므로 해시 자리에 아무 값이나 넣는다
        return userRepository.save(User.create(email, "not-used-in-league-test", nickname));
    }

    private LeagueCreateResponse createLeague(User user, String name) {
        return leagueService.createLeague(user.getId(), new LeagueCreateRequest(name));
    }

    /** T1-5(초대 코드 참가) 전이라, 멤버 참가 상태를 저장소로 직접 만든다 */
    private void joinAsMember(Long leagueId, User user) {
        League league = leagueRepository.findById(leagueId).orElseThrow();
        leagueUserRepository.save(LeagueUser.of(league, user, LeagueRole.MEMBER));
    }

    /** Riot 호출 없이 저장소로 바로 플레이어를 등록한다 (등록 API 자체는 LeaguePlayerServiceTest가 검증) */
    private Player addPlayerDirectly(Long leagueId, String gameName, String tagLine) {
        League league = leagueRepository.findById(leagueId).orElseThrow();
        Player player = playerRepository.save(Player.create("puuid-" + gameName + "-" + tagLine, gameName, tagLine));
        leaguePlayerRepository.save(LeaguePlayer.of(league, player, owner));
        return player;
    }

    // ===== 생성 =====

    @Test
    @DisplayName("리그를 만들면 만든 사람이 OWNER로 등록되고, 8자리 초대 코드가 생긴다")
    void create_success() {
        LeagueCreateResponse response = createLeague(owner, "우리 동네 솔랭 리그");

        assertThat(response.id()).isNotNull();
        assertThat(response.name()).isEqualTo("우리 동네 솔랭 리그");
        assertThat(response.inviteCode()).matches("[A-Z0-9]{8}");
        assertThat(response.isOwner()).isTrue();
        assertThat(response.memberCount()).isEqualTo(1);
        assertThat(response.playerCount()).isZero();

        LeagueUser ownerEntry = leagueUserRepository.findByLeagueIdAndUserId(response.id(), owner.getId()).orElseThrow();
        assertThat(ownerEntry.getRole()).isEqualTo(LeagueRole.OWNER);
        assertThat(ownerEntry.getJoinedAt()).isNotNull();
    }

    @Test
    @DisplayName("리그장인 리그가 이미 5개면 6번째는 LEAGUE_LIMIT_EXCEEDED")
    void create_limitExceeded() {
        for (int i = 1; i <= 5; i++) {
            createLeague(owner, "리그 " + i);
        }

        assertThatThrownBy(() -> createLeague(owner, "리그 6"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_LIMIT_EXCEEDED);

        // 다른 사람의 제한에는 영향이 없다
        assertThat(createLeague(member, "멤버의 리그").id()).isNotNull();
    }

    // ===== 내 리그 목록 =====

    @Test
    @DisplayName("내 리그 목록에는 내가 만든 리그와 멤버로 참가한 리그만, 참가한 순서대로 나온다")
    void myLeagues() {
        LeagueCreateResponse ownedByMe = createLeague(owner, "내가 만든 리그");
        LeagueCreateResponse joined = createLeague(member, "참가한 리그");
        joinAsMember(joined.id(), owner);
        createLeague(outsider, "상관없는 리그");

        List<LeagueSummaryResponse> leagues = leagueService.getMyLeagues(owner.getId());

        assertThat(leagues)
                .extracting(LeagueSummaryResponse::name, LeagueSummaryResponse::isOwner,
                        LeagueSummaryResponse::memberCount, LeagueSummaryResponse::playerCount)
                .containsExactly(
                        tuple("내가 만든 리그", true, 1L, 0L),
                        tuple("참가한 리그", false, 2L, 0L));
        assertThat(leagues.getFirst().id()).isEqualTo(ownedByMe.id());
    }

    @Test
    @DisplayName("참가한 리그가 없으면 빈 목록")
    void myLeagues_empty() {
        assertThat(leagueService.getMyLeagues(outsider.getId())).isEmpty();
    }

    // ===== 상세 =====

    @Test
    @DisplayName("리그 멤버는 상세를 볼 수 있다. 리그장 여부와 회원 수가 맞고, 플레이어는 아직 빈 목록이다")
    void detail_member() {
        LeagueCreateResponse created = createLeague(owner, "우리 리그");
        joinAsMember(created.id(), member);

        LeagueDetailResponse asOwner = leagueService.getLeague(owner.getId(), created.id());
        LeagueDetailResponse asMember = leagueService.getLeague(member.getId(), created.id());

        assertThat(asOwner.isOwner()).isTrue();
        assertThat(asMember.isOwner()).isFalse();
        assertThat(asMember.inviteCode()).isEqualTo(created.inviteCode());
        assertThat(asMember.memberCount()).isEqualTo(2);
        assertThat(asMember.players()).isEmpty();
    }

    @Test
    @DisplayName("리그 멤버가 아니면 상세를 볼 수 없다 (NOT_LEAGUE_MEMBER)")
    void detail_notMember() {
        LeagueCreateResponse created = createLeague(owner, "우리 리그");

        assertThatThrownBy(() -> leagueService.getLeague(outsider.getId(), created.id()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_MEMBER);
    }

    @Test
    @DisplayName("없는 리그는 LEAGUE_NOT_FOUND")
    void detail_notFound() {
        assertThatThrownBy(() -> leagueService.getLeague(owner.getId(), Long.MAX_VALUE))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_NOT_FOUND);
    }

    // ===== 삭제 =====

    @Test
    @DisplayName("리그장이 리그를 삭제하면 리그, 참가 회원 기록, 등록 플레이어 기록이 모두 지워지고 회원과 Player는 남는다")
    void delete_byOwner() {
        LeagueCreateResponse created = createLeague(owner, "우리 리그");
        joinAsMember(created.id(), member);
        Player player = addPlayerDirectly(created.id(), "Hide on bush", "KR1");

        leagueService.deleteLeague(owner.getId(), created.id());
        // DELETE를 DB에 반영하고, 1차 캐시를 비워서 DB에서 다시 읽게 한다
        entityManager.flush();
        entityManager.clear();

        assertThat(leagueRepository.findById(created.id())).isEmpty();
        assertThat(leagueUserRepository.countByLeagueId(created.id())).isZero();
        assertThat(leaguePlayerRepository.countByLeagueId(created.id())).isZero();
        // 회원과 Riot 계정(Player)은 지워지지 않는다 (다른 리그에서 쓸 수 있음, 명세 §8.2)
        assertThat(userRepository.findById(member.getId())).isPresent();
        assertThat(playerRepository.findById(player.getId())).isPresent();
    }

    @Test
    @DisplayName("리그장이 아니면 멤버여도 삭제할 수 없다 (NOT_LEAGUE_OWNER), 리그는 그대로 남는다")
    void delete_byMember() {
        LeagueCreateResponse created = createLeague(owner, "우리 리그");
        joinAsMember(created.id(), member);

        assertThatThrownBy(() -> leagueService.deleteLeague(member.getId(), created.id()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> leagueService.deleteLeague(outsider.getId(), created.id()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);

        assertThat(leagueRepository.findById(created.id())).isPresent();
    }

    // ===== 플레이어 정보 표시 (T1-6) =====

    @Test
    @DisplayName("리그 상세의 플레이어는 Riot ID 이름순: 숫자 → 영문(대소문자 섞지 않고 알파벳순) → 한글(가나다순), 이름이 같으면 태그순")
    void detail_playersSortedByRiotId() {
        LeagueCreateResponse created = createLeague(owner, "우리 리그");
        // 일부러 뒤섞인 순서로 등록한다
        addPlayerDirectly(created.id(), "하늘", "KR1");
        addPlayerDirectly(created.id(), "banana", "KR1");
        addPlayerDirectly(created.id(), "가람", "KR1");
        addPlayerDirectly(created.id(), "Cherry", "KR1");
        addPlayerDirectly(created.id(), "apple", "KR2");
        addPlayerDirectly(created.id(), "Apple", "KR1");
        addPlayerDirectly(created.id(), "123", "KR1");

        List<LeaguePlayerResponse> players = leagueService.getLeague(owner.getId(), created.id()).players();

        assertThat(players).extracting(LeaguePlayerResponse::riotId).containsExactly(
                "123#KR1", "Apple#KR1", "apple#KR2", "banana#KR1", "Cherry#KR1", "가람#KR1", "하늘#KR1");
    }

    @Test
    @DisplayName("내 리그 목록의 playerCount는 리그별 등록 플레이어 수다 (없으면 0)")
    void myLeagues_playerCount() {
        LeagueCreateResponse withPlayers = createLeague(owner, "플레이어 있는 리그");
        addPlayerDirectly(withPlayers.id(), "Hide on bush", "KR1");
        addPlayerDirectly(withPlayers.id(), "Faker", "KR1");
        createLeague(owner, "빈 리그");

        assertThat(leagueService.getMyLeagues(owner.getId()))
                .extracting(LeagueSummaryResponse::name, LeagueSummaryResponse::playerCount)
                .containsExactly(tuple("플레이어 있는 리그", 2L), tuple("빈 리그", 0L));
    }

    // ===== 초대 코드로 참가 (T1-5) =====

    private LeagueDetailResponse join(User user, String inviteCode) {
        return leagueService.joinLeague(user.getId(), new LeagueJoinRequest(inviteCode));
    }

    @Test
    @DisplayName("초대 코드로 참가하면 MEMBER로 등록되고, 리그 상세(isOwner=false, 회원 수 2)를 돌려준다")
    void join_success() {
        LeagueCreateResponse created = createLeague(owner, "우리 리그");

        LeagueDetailResponse response = join(member, created.inviteCode());

        assertThat(response.id()).isEqualTo(created.id());
        assertThat(response.name()).isEqualTo("우리 리그");
        assertThat(response.inviteCode()).isEqualTo(created.inviteCode());
        assertThat(response.isOwner()).isFalse();
        assertThat(response.memberCount()).isEqualTo(2);
        assertThat(response.players()).isEmpty();

        LeagueUser entry = leagueUserRepository.findByLeagueIdAndUserId(created.id(), member.getId()).orElseThrow();
        assertThat(entry.getRole()).isEqualTo(LeagueRole.MEMBER);
        assertThat(entry.getJoinedAt()).isNotNull();
    }

    @Test
    @DisplayName("참가한 뒤에는 그 리그가 내 리그 목록에 나오고, 상세도 볼 수 있다")
    void join_thenVisible() {
        LeagueCreateResponse created = createLeague(owner, "우리 리그");
        join(member, created.inviteCode());

        assertThat(leagueService.getMyLeagues(member.getId()))
                .extracting(LeagueSummaryResponse::id, LeagueSummaryResponse::isOwner)
                .containsExactly(tuple(created.id(), false));
        assertThat(leagueService.getLeague(member.getId(), created.id()).memberCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("초대 코드의 앞뒤 공백과 소문자는 정리해서 찾는다")
    void join_normalizesInviteCode() {
        LeagueCreateResponse created = createLeague(owner, "우리 리그");

        LeagueDetailResponse response = join(member, "  " + created.inviteCode().toLowerCase() + "  ");

        assertThat(response.id()).isEqualTo(created.id());
    }

    @Test
    @DisplayName("없는 초대 코드는 INVALID_INVITE_CODE")
    void join_invalidCode() {
        createLeague(owner, "우리 리그");

        // 생성기는 대문자+숫자만 만들므로 '-'가 든 코드는 절대 존재하지 않는다
        assertThatThrownBy(() -> join(member, "NO-CODE1"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_INVITE_CODE);
    }

    @Test
    @DisplayName("이미 참가한 리그에 다시 참가하면 ALREADY_JOINED, 회원 수는 늘지 않는다")
    void join_alreadyJoined() {
        LeagueCreateResponse created = createLeague(owner, "우리 리그");
        join(member, created.inviteCode());

        assertThatThrownBy(() -> join(member, created.inviteCode()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ALREADY_JOINED);
        assertThat(leagueUserRepository.countByLeagueId(created.id())).isEqualTo(2);
    }

    @Test
    @DisplayName("리그장이 자기 리그 코드를 입력하면 ALREADY_JOINED (이미 OWNER로 참가해 있음)")
    void join_ownerOwnLeague() {
        LeagueCreateResponse created = createLeague(owner, "우리 리그");

        assertThatThrownBy(() -> join(owner, created.inviteCode()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ALREADY_JOINED);
    }

    // ===== 랭킹 방식·공개 여부 (T4-4) =====

    @Test
    @DisplayName("설정을 보내지 않고 만들면 주간 상승량·비공개이고, 목록·상세에도 그렇게 나온다")
    void create_defaultSettings() {
        LeagueCreateResponse created = createLeague(owner, "기본 리그");

        assertThat(created.rankingMode()).isEqualTo(RankingMode.WEEKLY_GAIN);
        assertThat(created.visibility()).isEqualTo(LeagueVisibility.PRIVATE);
        assertThat(leagueService.getMyLeagues(owner.getId()).getFirst().rankingMode()).isEqualTo(RankingMode.WEEKLY_GAIN);
        assertThat(leagueService.getLeague(owner.getId(), created.id()).visibility()).isEqualTo(LeagueVisibility.PRIVATE);
    }

    @Test
    @DisplayName("티어 랭킹·공개로 만들면 그대로 저장되고 목록·상세에 나온다")
    void create_withSettings() {
        LeagueCreateResponse created = leagueService.createLeague(owner.getId(),
                new LeagueCreateRequest("티어 리그", RankingMode.TIER, LeagueVisibility.PUBLIC));
        entityManager.flush();
        entityManager.clear();

        assertThat(created.rankingMode()).isEqualTo(RankingMode.TIER);
        assertThat(created.visibility()).isEqualTo(LeagueVisibility.PUBLIC);
        League saved = leagueRepository.findById(created.id()).orElseThrow();
        assertThat(saved.getRankingMode()).isEqualTo(RankingMode.TIER);
        assertThat(saved.getVisibility()).isEqualTo(LeagueVisibility.PUBLIC);

        LeagueSummaryResponse summary = leagueService.getMyLeagues(owner.getId()).getFirst();
        assertThat(summary.rankingMode()).isEqualTo(RankingMode.TIER);
        assertThat(summary.visibility()).isEqualTo(LeagueVisibility.PUBLIC);
    }

    @Test
    @DisplayName("리그장은 이름·랭킹 방식·공개 여부를 바꿀 수 있고, 바뀐 상세가 돌아온다 (멤버·초대 코드는 그대로)")
    void updateSettings_byOwner() {
        LeagueCreateResponse created = createLeague(owner, "옛 이름");
        joinAsMember(created.id(), member);

        LeagueDetailResponse updated = leagueService.updateSettings(owner.getId(), created.id(),
                new LeagueSettingsRequest("새 이름", RankingMode.TIER, LeagueVisibility.PUBLIC));
        entityManager.flush();
        entityManager.clear();

        assertThat(updated.name()).isEqualTo("새 이름");
        assertThat(updated.rankingMode()).isEqualTo(RankingMode.TIER);
        assertThat(updated.visibility()).isEqualTo(LeagueVisibility.PUBLIC);
        assertThat(updated.memberCount()).isEqualTo(2);
        assertThat(updated.inviteCode()).isEqualTo(created.inviteCode());

        LeagueDetailResponse seenByMember = leagueService.getLeague(member.getId(), created.id());
        assertThat(seenByMember.name()).isEqualTo("새 이름");
        assertThat(seenByMember.rankingMode()).isEqualTo(RankingMode.TIER);

        // 다시 비공개·주간 상승량으로 되돌려도 멤버는 그대로
        leagueService.updateSettings(owner.getId(), created.id(),
                new LeagueSettingsRequest("새 이름", RankingMode.WEEKLY_GAIN, LeagueVisibility.PRIVATE));
        assertThat(leagueService.getLeague(member.getId(), created.id()).memberCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("리그장이 아니면 멤버든 외부인이든 NOT_LEAGUE_OWNER, 없는 리그는 LEAGUE_NOT_FOUND. 설정은 바뀌지 않는다")
    void updateSettings_rejected() {
        LeagueCreateResponse created = createLeague(owner, "우리 리그");
        joinAsMember(created.id(), member);
        LeagueSettingsRequest request = new LeagueSettingsRequest("바꾸려는 이름", RankingMode.TIER, LeagueVisibility.PUBLIC);

        assertThatThrownBy(() -> leagueService.updateSettings(member.getId(), created.id(), request))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> leagueService.updateSettings(outsider.getId(), created.id(), request))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> leagueService.updateSettings(owner.getId(), created.id() + 999, request))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_NOT_FOUND);

        League unchanged = leagueRepository.findById(created.id()).orElseThrow();
        assertThat(unchanged.getName()).isEqualTo("우리 리그");
        assertThat(unchanged.getRankingMode()).isEqualTo(RankingMode.WEEKLY_GAIN);
        assertThat(unchanged.getVisibility()).isEqualTo(LeagueVisibility.PRIVATE);
    }
}
