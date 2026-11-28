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
import io.github.limjunhee.lpranking.league.repository.JoinRequestRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueUserRepository;
import io.github.limjunhee.lpranking.riot.client.RiotApiClient;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 초대 코드 새로 만들기 (T4-12). 테스트 DB를 쓰고 테스트마다 롤백한다. Riot은 부르지 않는다.
 */
@SpringBootTest
@Transactional
class InviteCodeRegenerateTest {

    @Autowired
    private LeagueService leagueService;
    @Autowired
    private JoinRequestService joinRequestService;
    @Autowired
    private LeagueUserRepository leagueUserRepository;
    @Autowired
    private JoinRequestRepository joinRequestRepository;
    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private RiotApiClient riotApiClient;

    private User owner;
    private User member;
    private Long leagueId;
    private String oldCode;

    @BeforeEach
    void setUp() {
        owner = userRepository.save(User.create("owner@example.com", "not-used", "리그장"));
        member = userRepository.save(User.create("member@example.com", "not-used", "멤버"));
        leagueId = leagueService.createLeague(owner.getId(),
                new LeagueCreateRequest("친구 리그", RankingMode.WEEKLY_GAIN, LeagueVisibility.PRIVATE)).id();
        oldCode = leagueService.getLeague(owner.getId(), leagueId).inviteCode();
        leagueService.joinLeague(member.getId(), new LeagueJoinRequest(oldCode));
    }

    @Test
    @DisplayName("새로 만들면 예전 코드는 없는 코드(404)가 되고 새 코드로는 참가된다. 새 코드는 8자리이고 예전과 다르다")
    void regenerate_oldCodeStopsWorking() {
        String newCode = leagueService.regenerateInviteCode(owner.getId(), leagueId).inviteCode();

        assertThat(newCode).hasSize(8).isNotEqualTo(oldCode);
        assertThat(leagueService.getLeague(owner.getId(), leagueId).inviteCode()).isEqualTo(newCode);

        User newcomer = userRepository.save(User.create("new@example.com", "not-used", "새친구"));
        assertThatThrownBy(() -> leagueService.joinLeague(newcomer.getId(), new LeagueJoinRequest(oldCode)))
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_INVITE_CODE);
        assertThat(leagueService.joinLeague(newcomer.getId(), new LeagueJoinRequest(newCode)).isMember()).isTrue();
    }

    @Test
    @DisplayName("이미 들어온 멤버·대기 중인 참가 신청·차단은 그대로이고, 차단된 사람은 새 코드로도 들어올 수 없다")
    void regenerate_keepsMembersRequestsAndBans() {
        leagueService.updateSettings(owner.getId(), leagueId, new LeagueSettingsRequest(
                "친구 리그", RankingMode.WEEKLY_GAIN, LeagueVisibility.PUBLIC, JoinPolicy.APPROVAL));
        User applicant = userRepository.save(User.create("applicant@example.com", "not-used", "신청자"));
        joinRequestService.request(applicant.getId(), leagueId);
        User banned = userRepository.save(User.create("banned@example.com", "not-used", "차단됨"));
        leagueService.joinLeague(banned.getId(), new LeagueJoinRequest(oldCode));
        leagueService.kickMember(owner.getId(), leagueId, banned.getId(), true);

        String newCode = leagueService.regenerateInviteCode(owner.getId(), leagueId).inviteCode();

        assertThat(leagueUserRepository.existsByLeagueIdAndUserId(leagueId, member.getId())).isTrue();
        assertThat(joinRequestRepository.existsByLeagueIdAndUserId(leagueId, applicant.getId())).isTrue();
        assertThatThrownBy(() -> leagueService.joinLeague(banned.getId(), new LeagueJoinRequest(newCode)))
                .extracting("errorCode").isEqualTo(ErrorCode.BANNED_FROM_LEAGUE);
    }

    @Test
    @DisplayName("리그장만: 멤버·외부인 403, 없는 리그 404. 거절되면 코드는 그대로")
    void ownerOnly() {
        User outsider = userRepository.save(User.create("outsider@example.com", "not-used", "외부인"));

        assertThatThrownBy(() -> leagueService.regenerateInviteCode(member.getId(), leagueId))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> leagueService.regenerateInviteCode(outsider.getId(), leagueId))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> leagueService.regenerateInviteCode(owner.getId(), leagueId + 999))
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_NOT_FOUND);
        assertThat(leagueService.getLeague(owner.getId(), leagueId).inviteCode()).isEqualTo(oldCode);
    }
}
