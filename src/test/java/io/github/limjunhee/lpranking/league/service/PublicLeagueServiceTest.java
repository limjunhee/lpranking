package io.github.limjunhee.lpranking.league.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueDetailResponse;
import io.github.limjunhee.lpranking.league.dto.LeagueJoinRequest;
import io.github.limjunhee.lpranking.league.dto.LeaguePlayerRegisterRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueSettingsRequest;
import io.github.limjunhee.lpranking.league.dto.PublicLeaguePageResponse;
import io.github.limjunhee.lpranking.league.dto.PublicLeagueResponse;
import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.entity.LeaguePlayer;
import io.github.limjunhee.lpranking.league.entity.LeagueRole;
import io.github.limjunhee.lpranking.league.entity.LeagueVisibility;
import io.github.limjunhee.lpranking.league.entity.RankingMode;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueUserRepository;
import io.github.limjunhee.lpranking.player.entity.Division;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.entity.RankSnapshot;
import io.github.limjunhee.lpranking.player.entity.Tier;
import io.github.limjunhee.lpranking.player.repository.PlayerRepository;
import io.github.limjunhee.lpranking.player.repository.RankSnapshotRepository;
import io.github.limjunhee.lpranking.ranking.service.RankingService;
import io.github.limjunhee.lpranking.ranking.service.ScoreHistoryService;
import io.github.limjunhee.lpranking.riot.client.RiotApiClient;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 리그 찾기·공개 리그 둘러보기·바로 참가·나가기 (T4-5), 멤버 내보내기 (T4-7), 리그장 넘기기 (T4-9). 테스트 DB를 쓰고 테스트마다 롤백한다.
 * Riot은 부르지 않는다(둘러보기·참가·나가기는 Riot과 관계없고, 등록 거절은 Riot 전에 끝나야 한다).
 */
@SpringBootTest
@Transactional
class PublicLeagueServiceTest {

    @Autowired
    private LeagueService leagueService;
    @Autowired
    private LeaguePlayerService leaguePlayerService;
    @Autowired
    private RankingService rankingService;
    @Autowired
    private ScoreHistoryService scoreHistoryService;
    @Autowired
    private LeagueRepository leagueRepository;
    @Autowired
    private LeagueUserRepository leagueUserRepository;
    @Autowired
    private LeaguePlayerRepository leaguePlayerRepository;
    @Autowired
    private PlayerRepository playerRepository;
    @Autowired
    private RankSnapshotRepository rankSnapshotRepository;
    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private RiotApiClient riotApiClient;

    private User owner;
    private User visitor;

    @BeforeEach
    void setUp() {
        owner = saveUser("owner", "리그장");
        visitor = saveUser("visitor", "구경꾼");
    }

    private User saveUser(String id, String nickname) {
        return userRepository.save(User.create(id + "@example.com", "not-used", nickname));
    }

    private Long createLeague(User leagueOwner, String name, LeagueVisibility visibility) {
        return leagueService.createLeague(leagueOwner.getId(),
                new LeagueCreateRequest(name, RankingMode.WEEKLY_GAIN, visibility)).id();
    }

    private Player addPlayer(Long leagueId, String gameName, User addedBy) {
        Player player = playerRepository.save(Player.create("puuid-" + gameName, gameName, "KR1"));
        League league = leagueRepository.findById(leagueId).orElseThrow();
        leaguePlayerRepository.save(LeaguePlayer.of(league, player, addedBy));
        return player;
    }

    private static List<String> names(PublicLeaguePageResponse page) {
        return page.leagues().stream().map(PublicLeagueResponse::name).toList();
    }

    // ===== 리그 찾기 목록 =====

    @Test
    @DisplayName("공개 리그만 최신순으로 나오고, 리그장 닉네임·멤버 수·플레이어 수·참가 여부가 맞다")
    void publicList_onlyPublicNewestFirst() {
        Long older = createLeague(owner, "먼저 만든 공개", LeagueVisibility.PUBLIC);
        createLeague(owner, "비공개 리그", LeagueVisibility.PRIVATE);
        Long newer = createLeague(owner, "나중에 만든 공개", LeagueVisibility.PUBLIC);
        addPlayer(newer, "친구", owner);
        leagueService.joinPublicLeague(visitor.getId(), older);

        PublicLeaguePageResponse page = leagueService.getPublicLeagues(visitor.getId(), null, 0);

        assertThat(names(page)).containsExactly("나중에 만든 공개", "먼저 만든 공개");
        PublicLeagueResponse first = page.leagues().get(0);
        assertThat(first.ownerNickname()).isEqualTo("리그장");
        assertThat(first.memberCount()).isEqualTo(1);
        assertThat(first.playerCount()).isEqualTo(1);
        assertThat(first.joined()).isFalse();
        assertThat(first.createdAt()).isNotNull();
        PublicLeagueResponse second = page.leagues().get(1);
        assertThat(second.memberCount()).isEqualTo(2);
        assertThat(second.joined()).isTrue();
        assertThat(page.totalElements()).isEqualTo(2);
        assertThat(page.totalPages()).isEqualTo(1);
        assertThat(page.page()).isZero();
    }

    @Test
    @DisplayName("이름 검색: 포함·대소문자 무시·앞뒤 공백 무시, %와 _는 글자 그대로 찾는다")
    void publicList_search() {
        createLeague(owner, "Solo Rank 모임", LeagueVisibility.PUBLIC);
        createLeague(owner, "100% 승률", LeagueVisibility.PUBLIC);
        createLeague(owner, "a_b 리그", LeagueVisibility.PUBLIC);
        createLeague(owner, "axb 리그", LeagueVisibility.PUBLIC);

        assertThat(names(leagueService.getPublicLeagues(visitor.getId(), "  solo rank ", 0))).containsExactly("Solo Rank 모임");
        assertThat(names(leagueService.getPublicLeagues(visitor.getId(), "%", 0))).containsExactly("100% 승률");
        assertThat(names(leagueService.getPublicLeagues(visitor.getId(), "a_b", 0))).containsExactly("a_b 리그");
        assertThat(names(leagueService.getPublicLeagues(visitor.getId(), "없는 이름", 0))).isEmpty();
        assertThat(leagueService.getPublicLeagues(visitor.getId(), "", 0).totalElements()).isEqualTo(4);
    }

    @Test
    @DisplayName("한 페이지 20개: 공개 리그 21개면 첫 페이지 20개, 둘째 페이지 1개(가장 먼저 만든 리그)")
    void publicList_paging() {
        List<User> owners = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            owners.add(saveUser("owner" + i, "리그장" + i));
        }
        for (int i = 1; i <= 21; i++) {
            createLeague(owners.get((i - 1) / 5), "공개 " + i, LeagueVisibility.PUBLIC);
        }

        PublicLeaguePageResponse first = leagueService.getPublicLeagues(visitor.getId(), null, 0);
        PublicLeaguePageResponse second = leagueService.getPublicLeagues(visitor.getId(), null, 1);

        assertThat(first.leagues()).hasSize(LeagueService.PUBLIC_PAGE_SIZE);
        assertThat(first.leagues().getFirst().name()).isEqualTo("공개 21");
        assertThat(first.totalPages()).isEqualTo(2);
        assertThat(names(second)).containsExactly("공개 1");
        assertThat(leagueService.getPublicLeagues(visitor.getId(), null, 5).leagues()).isEmpty();
    }

    @Test
    @DisplayName("LIKE 이스케이프: %·_·! 앞에 !를 붙인다")
    void escapeLike() {
        assertThat(LeagueService.escapeLike("100%_a!")).isEqualTo("100!%!_a!!");
    }

    // ===== 둘러보기 (멤버가 아닐 때) =====

    @Test
    @DisplayName("공개 리그는 멤버가 아니어도 상세를 볼 수 있다: isMember=false, 초대 코드는 null")
    void publicDetail_visibleToNonMember() {
        Long leagueId = createLeague(owner, "공개 리그", LeagueVisibility.PUBLIC);

        LeagueDetailResponse detail = leagueService.getLeague(visitor.getId(), leagueId);

        assertThat(detail.isMember()).isFalse();
        assertThat(detail.isOwner()).isFalse();
        assertThat(detail.inviteCode()).isNull();
        assertThat(leagueService.getLeague(owner.getId(), leagueId).inviteCode()).isNotNull();
        assertThat(leagueService.getLeague(owner.getId(), leagueId).isMember()).isTrue();
    }

    @Test
    @DisplayName("비공개 리그는 멤버가 아니면 상세·랭킹·이력 모두 403 NOT_LEAGUE_MEMBER")
    void privateLeague_stillForbidden() {
        Long leagueId = createLeague(owner, "비공개", LeagueVisibility.PRIVATE);
        Player player = addPlayer(leagueId, "친구", owner);

        assertThatThrownBy(() -> leagueService.getLeague(visitor.getId(), leagueId))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_MEMBER);
        assertThatThrownBy(() -> rankingService.getWeeklyRanking(visitor.getId(), leagueId))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_MEMBER);
        assertThatThrownBy(() -> scoreHistoryService.getHistory(visitor.getId(), leagueId, player.getId(), 7))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_MEMBER);
    }

    @Test
    @DisplayName("공개 리그는 멤버가 아니어도 랭킹·점수 이력을 볼 수 있다")
    void publicLeague_rankingAndHistoryVisible() {
        Long leagueId = createLeague(owner, "공개 리그", LeagueVisibility.PUBLIC);
        Player player = addPlayer(leagueId, "친구", owner);
        rankSnapshotRepository.save(RankSnapshot.soloRank(player, Tier.GOLD, Division.I, 20, 10, 10, 1520,
                LocalDateTime.now().minusHours(1)));

        assertThat(rankingService.getWeeklyRanking(visitor.getId(), leagueId).rankings()).hasSize(1);
        assertThat(scoreHistoryService.getHistory(visitor.getId(), leagueId, player.getId(), 7).history()).isNotEmpty();
    }

    @Test
    @DisplayName("공개 리그를 둘러보는 사람은 Riot ID를 등록할 수 없다 (403, Riot도 부르지 않음)")
    void publicLeague_nonMemberCannotRegister() {
        Long leagueId = createLeague(owner, "공개 리그", LeagueVisibility.PUBLIC);

        assertThatThrownBy(() -> leaguePlayerService.registerPlayer(visitor.getId(), leagueId,
                new LeaguePlayerRegisterRequest("Hide on bush", "KR1")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_MEMBER);
        verifyNoInteractions(riotApiClient);
    }

    // ===== 공개 리그 바로 참가 =====

    @Test
    @DisplayName("공개 리그는 초대 코드 없이 바로 참가한다: 멤버가 되고 상세(초대 코드 포함)가 돌아온다")
    void joinPublic_success() {
        Long leagueId = createLeague(owner, "공개 리그", LeagueVisibility.PUBLIC);

        LeagueDetailResponse joined = leagueService.joinPublicLeague(visitor.getId(), leagueId);

        assertThat(joined.isMember()).isTrue();
        assertThat(joined.inviteCode()).isNotNull();
        assertThat(joined.memberCount()).isEqualTo(2);
        assertThat(leagueUserRepository.existsByLeagueIdAndUserId(leagueId, visitor.getId())).isTrue();
        assertThat(leagueService.getMyLeagues(visitor.getId())).extracting("id").containsExactly(leagueId);
    }

    @Test
    @DisplayName("바로 참가 거절: 비공개 403 LEAGUE_NOT_PUBLIC, 이미 멤버 409(리그장 포함), 없는 리그 404")
    void joinPublic_rejected() {
        Long privateId = createLeague(owner, "비공개", LeagueVisibility.PRIVATE);
        Long publicId = createLeague(owner, "공개", LeagueVisibility.PUBLIC);
        leagueService.joinPublicLeague(visitor.getId(), publicId);

        assertThatThrownBy(() -> leagueService.joinPublicLeague(visitor.getId(), privateId))
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_NOT_PUBLIC);
        assertThatThrownBy(() -> leagueService.joinPublicLeague(visitor.getId(), publicId))
                .extracting("errorCode").isEqualTo(ErrorCode.ALREADY_JOINED);
        assertThatThrownBy(() -> leagueService.joinPublicLeague(owner.getId(), publicId))
                .extracting("errorCode").isEqualTo(ErrorCode.ALREADY_JOINED);
        assertThatThrownBy(() -> leagueService.joinPublicLeague(visitor.getId(), publicId + 999))
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_NOT_FOUND);
    }

    // ===== 리그 나가기 =====

    @Test
    @DisplayName("멤버는 나갈 수 있다: 참가 기록만 지워지고, 그 사람이 등록한 Riot ID는 리그에 남는다. 공개 리그면 다시 참가할 수 있다")
    void leave_member() {
        Long leagueId = createLeague(owner, "공개 리그", LeagueVisibility.PUBLIC);
        leagueService.joinPublicLeague(visitor.getId(), leagueId);
        Player addedByVisitor = addPlayer(leagueId, "구경꾼친구", visitor);

        leagueService.leaveLeague(visitor.getId(), leagueId);

        assertThat(leagueUserRepository.existsByLeagueIdAndUserId(leagueId, visitor.getId())).isFalse();
        assertThat(leaguePlayerRepository.existsByLeagueIdAndPlayerId(leagueId, addedByVisitor.getId())).isTrue();
        assertThat(leagueService.getMyLeagues(visitor.getId())).isEmpty();
        assertThat(leagueService.getLeague(visitor.getId(), leagueId).isMember()).isFalse();

        assertThat(leagueService.joinPublicLeague(visitor.getId(), leagueId).isMember()).isTrue();
    }

    @Test
    @DisplayName("나가기 거절: 리그장 400 OWNER_CANNOT_LEAVE, 멤버가 아니면 403, 없는 리그 404")
    void leave_rejected() {
        Long leagueId = createLeague(owner, "공개 리그", LeagueVisibility.PUBLIC);

        assertThatThrownBy(() -> leagueService.leaveLeague(owner.getId(), leagueId))
                .extracting("errorCode").isEqualTo(ErrorCode.OWNER_CANNOT_LEAVE);
        assertThatThrownBy(() -> leagueService.leaveLeague(visitor.getId(), leagueId))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_MEMBER);
        assertThatThrownBy(() -> leagueService.leaveLeague(visitor.getId(), leagueId + 999))
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_NOT_FOUND);
        assertThat(leagueUserRepository.existsByLeagueIdAndUserId(leagueId, owner.getId())).isTrue();
    }

    @Test
    @DisplayName("공개에서 비공개로 바뀌면 둘러보던 사람은 403, 이미 들어온 멤버는 그대로")
    void becamePrivate_memberStays() {
        Long leagueId = createLeague(owner, "공개 리그", LeagueVisibility.PUBLIC);
        User member = saveUser("member", "멤버");
        leagueService.joinPublicLeague(member.getId(), leagueId);

        leagueService.updateSettings(owner.getId(), leagueId, new LeagueSettingsRequest(
                "공개 리그", RankingMode.WEEKLY_GAIN, LeagueVisibility.PRIVATE));

        assertThatThrownBy(() -> leagueService.getLeague(visitor.getId(), leagueId))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_MEMBER);
        assertThat(leagueService.getLeague(member.getId(), leagueId).isMember()).isTrue();
        assertThat(leagueService.getPublicLeagues(visitor.getId(), null, 0).leagues()).isEmpty();
    }

    // ===== 멤버 내보내기 (T4-7) =====

    @Test
    @DisplayName("리그장은 멤버를 내보낼 수 있다: 참가 기록만 지워지고 그 사람이 등록한 Riot ID는 남는다. 다시 들어오는 것은 막지 않는다")
    void kick_member() {
        Long leagueId = createLeague(owner, "공개 리그", LeagueVisibility.PUBLIC);
        leagueService.joinPublicLeague(visitor.getId(), leagueId);
        Player addedByVisitor = addPlayer(leagueId, "구경꾼친구", visitor);

        leagueService.kickMember(owner.getId(), leagueId, visitor.getId(), false);

        assertThat(leagueUserRepository.existsByLeagueIdAndUserId(leagueId, visitor.getId())).isFalse();
        assertThat(leaguePlayerRepository.existsByLeagueIdAndPlayerId(leagueId, addedByVisitor.getId())).isTrue();
        assertThat(leagueService.getMyLeagues(visitor.getId())).isEmpty();
        assertThat(leagueService.getMembers(owner.getId(), leagueId))
                .extracting("nickname").containsExactly("리그장");
        assertThat(leagueService.getLeague(visitor.getId(), leagueId).isMember()).isFalse();

        assertThat(leagueService.joinPublicLeague(visitor.getId(), leagueId).isMember()).isTrue();
    }

    @Test
    @DisplayName("비공개 리그에서 내보내진 사람은 리그를 볼 수 없다(403)")
    void kick_fromPrivate_forbidden() {
        Long leagueId = createLeague(owner, "비공개 리그", LeagueVisibility.PRIVATE);
        String inviteCode = leagueService.getLeague(owner.getId(), leagueId).inviteCode();
        leagueService.joinLeague(visitor.getId(), new LeagueJoinRequest(inviteCode));

        leagueService.kickMember(owner.getId(), leagueId, visitor.getId(), false);

        assertThatThrownBy(() -> leagueService.getLeague(visitor.getId(), leagueId))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_MEMBER);
    }

    @Test
    @DisplayName("내보내기 거절: 리그장이 아니면 403(멤버·외부인), 리그장 자신 400, 멤버가 아닌 회원 404, 없는 리그 404")
    void kick_rejected() {
        Long leagueId = createLeague(owner, "공개 리그", LeagueVisibility.PUBLIC);
        User member = saveUser("member", "멤버");
        leagueService.joinPublicLeague(member.getId(), leagueId);
        leagueService.joinPublicLeague(visitor.getId(), leagueId);
        User outsider = saveUser("outsider", "외부인");

        assertThatThrownBy(() -> leagueService.kickMember(member.getId(), leagueId, visitor.getId(), false))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> leagueService.kickMember(outsider.getId(), leagueId, visitor.getId(), false))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> leagueService.kickMember(member.getId(), leagueId, owner.getId(), false))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> leagueService.kickMember(owner.getId(), leagueId, owner.getId(), false))
                .extracting("errorCode").isEqualTo(ErrorCode.CANNOT_KICK_OWNER);
        assertThatThrownBy(() -> leagueService.kickMember(owner.getId(), leagueId, outsider.getId(), false))
                .extracting("errorCode").isEqualTo(ErrorCode.MEMBER_NOT_FOUND);
        assertThatThrownBy(() -> leagueService.kickMember(owner.getId(), leagueId + 999, visitor.getId(), false))
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_NOT_FOUND);

        assertThat(leagueService.getMembers(owner.getId(), leagueId)).hasSize(3);
    }

    // ===== 리그장 넘기기 (T4-9) =====

    @Test
    @DisplayName("리그장 넘기기: 리그장과 역할이 바뀌고, 예전 리그장은 멤버로 남아 나갈 수 있다. 초대 코드·Riot ID·참가 신청은 그대로")
    void transfer_success() {
        Long leagueId = createLeague(owner, "공개 리그", LeagueVisibility.PUBLIC);
        leagueService.joinPublicLeague(visitor.getId(), leagueId);
        Player addedByOwner = addPlayer(leagueId, "리그장친구", owner);
        String inviteCode = leagueService.getLeague(owner.getId(), leagueId).inviteCode();

        leagueService.transferOwnership(owner.getId(), leagueId, visitor.getId());

        League league = leagueRepository.findById(leagueId).orElseThrow();
        assertThat(league.isOwnedBy(visitor.getId())).isTrue();
        assertThat(leagueUserRepository.findByLeagueIdAndUserId(leagueId, visitor.getId()).orElseThrow().getRole())
                .isEqualTo(LeagueRole.OWNER);
        assertThat(leagueUserRepository.findByLeagueIdAndUserId(leagueId, owner.getId()).orElseThrow().getRole())
                .isEqualTo(LeagueRole.MEMBER);
        assertThat(leagueService.getLeague(visitor.getId(), leagueId).isOwner()).isTrue();
        assertThat(leagueService.getLeague(visitor.getId(), leagueId).inviteCode()).isEqualTo(inviteCode);
        assertThat(leagueService.getLeague(owner.getId(), leagueId).isOwner()).isFalse();
        assertThat(leaguePlayerRepository.existsByLeagueIdAndPlayerId(leagueId, addedByOwner.getId())).isTrue();
        assertThat(leagueService.getMembers(owner.getId(), leagueId))
                .extracting("nickname").containsExactly("구경꾼", "리그장");

        leagueService.leaveLeague(owner.getId(), leagueId);
        assertThat(leagueUserRepository.existsByLeagueIdAndUserId(leagueId, owner.getId())).isFalse();
    }

    @Test
    @DisplayName("넘긴 뒤에는 예전 리그장이 설정·내보내기·다시 넘기기를 할 수 없고(403), 새 리그장은 할 수 있다")
    void transfer_permissionsMove() {
        Long leagueId = createLeague(owner, "공개 리그", LeagueVisibility.PUBLIC);
        leagueService.joinPublicLeague(visitor.getId(), leagueId);
        leagueService.transferOwnership(owner.getId(), leagueId, visitor.getId());
        LeagueSettingsRequest settings = new LeagueSettingsRequest("이름 바꿈", RankingMode.TIER, LeagueVisibility.PUBLIC);

        assertThatThrownBy(() -> leagueService.updateSettings(owner.getId(), leagueId, settings))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> leagueService.kickMember(owner.getId(), leagueId, visitor.getId(), false))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> leagueService.transferOwnership(owner.getId(), leagueId, owner.getId()))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);

        assertThat(leagueService.updateSettings(visitor.getId(), leagueId, settings).name()).isEqualTo("이름 바꿈");
        leagueService.transferOwnership(visitor.getId(), leagueId, owner.getId());
        assertThat(leagueRepository.findById(leagueId).orElseThrow().isOwnedBy(owner.getId())).isTrue();
    }

    @Test
    @DisplayName("넘기기 거절: 리그장이 아니면 403, 자기 자신 400, 멤버가 아닌 회원 404, 받는 사람이 리그 5개의 리그장이면 400, 없는 리그 404")
    void transfer_rejected() {
        Long leagueId = createLeague(owner, "공개 리그", LeagueVisibility.PUBLIC);
        leagueService.joinPublicLeague(visitor.getId(), leagueId);
        User outsider = saveUser("outsider", "외부인");

        assertThatThrownBy(() -> leagueService.transferOwnership(visitor.getId(), leagueId, visitor.getId()))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> leagueService.transferOwnership(owner.getId(), leagueId, owner.getId()))
                .extracting("errorCode").isEqualTo(ErrorCode.ALREADY_OWNER);
        assertThatThrownBy(() -> leagueService.transferOwnership(owner.getId(), leagueId, outsider.getId()))
                .extracting("errorCode").isEqualTo(ErrorCode.MEMBER_NOT_FOUND);
        assertThatThrownBy(() -> leagueService.transferOwnership(owner.getId(), leagueId + 999, visitor.getId()))
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_NOT_FOUND);

        for (int i = 1; i <= 5; i++) {
            createLeague(visitor, "구경꾼 리그 " + i, LeagueVisibility.PRIVATE);
        }
        assertThatThrownBy(() -> leagueService.transferOwnership(owner.getId(), leagueId, visitor.getId()))
                .extracting("errorCode").isEqualTo(ErrorCode.TRANSFER_TARGET_LEAGUE_LIMIT);

        assertThat(leagueRepository.findById(leagueId).orElseThrow().isOwnedBy(owner.getId())).isTrue();
    }

    @Test
    @DisplayName("리그장이 나가려고 하면 넘기기나 삭제를 안내한다")
    void ownerLeave_messageMentionsTransfer() {
        Long leagueId = createLeague(owner, "공개 리그", LeagueVisibility.PUBLIC);

        assertThatThrownBy(() -> leagueService.leaveLeague(owner.getId(), leagueId))
                .hasMessageContaining("리그장을 넘기거나");
    }
}
