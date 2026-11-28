package io.github.limjunhee.lpranking.league.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import io.github.limjunhee.lpranking.ranking.service.WeeklyResultService;
import org.springframework.dao.DataIntegrityViolationException;

import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.dto.LeagueJoinRequest;
import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.entity.LeagueUser;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.league.repository.JoinRequestRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueUserRepository;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 같은 사람이 거의 동시에 두 번 참가할 때의 처리 테스트 (T1-5).
 *
 * 두 요청이 모두 "아직 참가 안 함" 확인을 통과한 뒤, 늦은 쪽의 INSERT가 DB UNIQUE 제약
 * (uk_league_users_league_user)에 걸리는 상황이다. 실제 동시 요청은 테스트로 재현하기 어려워서,
 * 저장소를 Mockito 가짜 객체로 바꿔 "확인은 통과했는데 저장에서 제약 위반" 상황을 직접 만든다.
 */
@ExtendWith(MockitoExtension.class)
class LeagueServiceJoinRaceTest {

    private static final Long USER_ID = 2L;
    private static final String INVITE_CODE = "K7Q2M9XA";

    @Mock
    private LeagueRepository leagueRepository;
    @Mock
    private LeagueUserRepository leagueUserRepository;
    @Mock
    private JoinRequestRepository joinRequestRepository;
    @Mock
    private LeagueBanService leagueBanService;
    @Mock
    private WeeklyResultService weeklyResultService;
    @Mock
    private LeaguePlayerRepository leaguePlayerRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private InviteCodeGenerator inviteCodeGenerator;

    @Test
    @DisplayName("중복 확인을 통과했어도 저장 중 UNIQUE 제약에 걸리면 500이 아니라 ALREADY_JOINED")
    void uniqueViolationBecomesAlreadyJoined() {
        LeagueService leagueService =
                new LeagueService(leagueRepository, leagueUserRepository, leaguePlayerRepository, userRepository, inviteCodeGenerator,
                new LeagueAccessChecker(leagueRepository, leagueUserRepository), joinRequestRepository, leagueBanService, weeklyResultService, 5);
        User owner = User.create("owner@example.com", "hashed", "리그장");
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(User.create("member@example.com", "hashed", "멤버")));
        given(leagueRepository.findByInviteCode(INVITE_CODE)).willReturn(Optional.of(League.create("우리 리그", INVITE_CODE, owner)));
        given(leagueUserRepository.existsByLeagueIdAndUserId(any(), eq(USER_ID))).willReturn(false);
        given(leagueUserRepository.saveAndFlush(any(LeagueUser.class)))
                .willThrow(new DataIntegrityViolationException("Duplicate entry for key 'uk_league_users_league_user'"));

        assertThatThrownBy(() -> leagueService.joinLeague(USER_ID, new LeagueJoinRequest(INVITE_CODE)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ALREADY_JOINED);
    }
}
