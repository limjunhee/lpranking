package io.github.limjunhee.lpranking.league.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueJoinRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueSettingsRequest;
import io.github.limjunhee.lpranking.league.entity.JoinPolicy;
import io.github.limjunhee.lpranking.league.entity.LeagueVisibility;
import io.github.limjunhee.lpranking.league.entity.RankingMode;
import io.github.limjunhee.lpranking.league.repository.LeagueBanRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueUserRepository;
import io.github.limjunhee.lpranking.riot.client.RiotApiClient;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 멤버 차단 (T4-11). 테스트 DB를 쓰고 테스트마다 롤백한다. Riot은 부르지 않는다.
 */
@SpringBootTest
@Transactional
class LeagueBanServiceTest {

    @Autowired
    private LeagueService leagueService;
    @Autowired
    private LeagueBanService leagueBanService;
    @Autowired
    private JoinRequestService joinRequestService;
    @Autowired
    private LeagueBanRepository leagueBanRepository;
    @Autowired
    private LeagueUserRepository leagueUserRepository;
    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private RiotApiClient riotApiClient;

    private User owner;
    private User member;
    private Long leagueId;
    private String inviteCode;

    @BeforeEach
    void setUp() {
        owner = userRepository.save(User.create("owner@example.com", "not-used", "리그장"));
        member = userRepository.save(User.create("member@example.com", "not-used", "멤버"));
        leagueId = leagueService.createLeague(owner.getId(),
                new LeagueCreateRequest("공개 리그", RankingMode.WEEKLY_GAIN, LeagueVisibility.PUBLIC)).id();
        inviteCode = leagueService.getLeague(owner.getId(), leagueId).inviteCode();
        leagueService.joinPublicLeague(member.getId(), leagueId);
    }

    private void useApproval() {
        leagueService.updateSettings(owner.getId(), leagueId, new LeagueSettingsRequest(
                "공개 리그", RankingMode.WEEKLY_GAIN, LeagueVisibility.PUBLIC, JoinPolicy.APPROVAL));
    }

    @Test
    @DisplayName("차단하며 내보내면 바로 참가·초대 코드·참가 신청이 모두 403 BANNED_FROM_LEAGUE (차단 사실은 말하지 않는 문구)")
    void kickWithBan_blocksEveryWayIn() {
        leagueService.kickMember(owner.getId(), leagueId, member.getId(), true);

        assertThat(leagueUserRepository.existsByLeagueIdAndUserId(leagueId, member.getId())).isFalse();
        assertThatThrownBy(() -> leagueService.joinPublicLeague(member.getId(), leagueId))
                .extracting("errorCode").isEqualTo(ErrorCode.BANNED_FROM_LEAGUE);
        assertThatThrownBy(() -> leagueService.joinLeague(member.getId(), new LeagueJoinRequest(inviteCode)))
                .extracting("errorCode").isEqualTo(ErrorCode.BANNED_FROM_LEAGUE);
        useApproval();
        assertThatThrownBy(() -> joinRequestService.request(member.getId(), leagueId))
                .hasMessage("이 리그에는 참가할 수 없습니다.")
                .extracting("errorCode").isEqualTo(ErrorCode.BANNED_FROM_LEAGUE);

        assertThat(leagueBanService.list(owner.getId(), leagueId))
                .extracting("nickname").containsExactly("멤버");
        assertThat(leagueBanService.list(owner.getId(), leagueId).get(0).bannedAt()).isNotNull();
    }

    @Test
    @DisplayName("차단 없이 내보내면 차단 기록이 생기지 않고 바로 다시 참가할 수 있다 (T4-7 그대로)")
    void kickWithoutBan_noBan() {
        leagueService.kickMember(owner.getId(), leagueId, member.getId(), false);

        assertThat(leagueBanRepository.existsByLeagueIdAndUserId(leagueId, member.getId())).isFalse();
        assertThat(leagueService.joinLeague(member.getId(), new LeagueJoinRequest(inviteCode)).isMember()).isTrue();
    }

    @Test
    @DisplayName("차단을 풀면 다시 참가할 수 있고, 이미 풀린 차단을 또 풀면 404 BAN_NOT_FOUND")
    void unban_allowsRejoin() {
        leagueService.kickMember(owner.getId(), leagueId, member.getId(), true);

        leagueBanService.unban(owner.getId(), leagueId, member.getId());

        assertThat(leagueBanService.list(owner.getId(), leagueId)).isEmpty();
        assertThat(leagueService.joinPublicLeague(member.getId(), leagueId).isMember()).isTrue();
        assertThatThrownBy(() -> leagueBanService.unban(owner.getId(), leagueId, member.getId()))
                .extracting("errorCode").isEqualTo(ErrorCode.BAN_NOT_FOUND);
    }

    @Test
    @DisplayName("차단 목록·해제는 리그장만: 멤버·외부인 403, 없는 리그 404")
    void ownerOnly() {
        User outsider = userRepository.save(User.create("outsider@example.com", "not-used", "외부인"));
        User other = userRepository.save(User.create("other@example.com", "not-used", "다른멤버"));
        leagueService.joinPublicLeague(other.getId(), leagueId);
        leagueService.kickMember(owner.getId(), leagueId, member.getId(), true);

        assertThatThrownBy(() -> leagueBanService.list(other.getId(), leagueId))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> leagueBanService.list(outsider.getId(), leagueId))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> leagueBanService.unban(other.getId(), leagueId, member.getId()))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> leagueBanService.list(owner.getId(), leagueId + 999))
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_NOT_FOUND);
        assertThat(leagueBanRepository.existsByLeagueIdAndUserId(leagueId, member.getId())).isTrue();
    }

    @Test
    @DisplayName("차단은 리그에 붙어 있어 리그장이 바뀌어도 남고, 새 리그장이 관리한다. 리그를 지우면 차단 기록도 지워진다")
    void banStaysWithLeague_andIsDeletedWithIt() {
        User other = userRepository.save(User.create("other@example.com", "not-used", "다른멤버"));
        leagueService.joinPublicLeague(other.getId(), leagueId);
        leagueService.kickMember(owner.getId(), leagueId, member.getId(), true);

        leagueService.transferOwnership(owner.getId(), leagueId, other.getId());

        assertThat(leagueBanService.list(other.getId(), leagueId)).extracting("nickname").containsExactly("멤버");
        assertThatThrownBy(() -> leagueBanService.list(owner.getId(), leagueId))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> leagueService.joinPublicLeague(member.getId(), leagueId))
                .extracting("errorCode").isEqualTo(ErrorCode.BANNED_FROM_LEAGUE);

        leagueService.deleteLeague(other.getId(), leagueId);
        assertThat(leagueBanRepository.findAllWithUserByLeagueId(leagueId)).isEmpty();
    }

    @Test
    @DisplayName("차단은 그 리그에만: 같은 사람이 다른 공개 리그에는 참가할 수 있다")
    void banIsPerLeague() {
        leagueService.kickMember(owner.getId(), leagueId, member.getId(), true);
        Long otherLeague = leagueService.createLeague(owner.getId(),
                new LeagueCreateRequest("다른 리그", RankingMode.WEEKLY_GAIN, LeagueVisibility.PUBLIC)).id();

        assertThat(leagueService.joinPublicLeague(member.getId(), otherLeague).isMember()).isTrue();
    }
}
