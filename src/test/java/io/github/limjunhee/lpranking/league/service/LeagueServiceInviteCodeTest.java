package io.github.limjunhee.lpranking.league.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import io.github.limjunhee.lpranking.ranking.service.WeeklyResultService;

import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateResponse;
import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.league.repository.JoinRequestRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueUserRepository;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 초대 코드가 겹칠 때의 재시도 테스트 (명세 §6.2 "중복이면 다시 생성, 최대 5회").
 *
 * 실제 생성기로는 겹치는 상황을 만들 수 없어서(경우의 수 약 2.8조), 생성기와 저장소를 Mockito 가짜 객체로 바꿨다.
 * DB 없이 LeagueService의 재시도 로직만 검증한다.
 */
@ExtendWith(MockitoExtension.class)
class LeagueServiceInviteCodeTest {

    private static final Long USER_ID = 1L;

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

    private LeagueService leagueService;

    @BeforeEach
    void setUp() {
        leagueService = new LeagueService(leagueRepository, leagueUserRepository, leaguePlayerRepository, userRepository, inviteCodeGenerator,
                new LeagueAccessChecker(leagueRepository, leagueUserRepository), joinRequestRepository, leagueBanService, weeklyResultService, 5);
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(User.create("owner@example.com", "hashed", "리그장")));
        given(leagueRepository.countByOwnerId(USER_ID)).willReturn(0L);
    }

    @Test
    @DisplayName("만든 초대 코드가 이미 있으면 다시 만들어서, 겹치지 않는 코드로 리그를 저장한다")
    void retryWhenDuplicated() {
        given(inviteCodeGenerator.generate()).willReturn("DUPLICAT", "FRESH001");
        given(leagueRepository.existsByInviteCode("DUPLICAT")).willReturn(true);
        given(leagueRepository.existsByInviteCode("FRESH001")).willReturn(false);
        given(leagueRepository.save(any(League.class))).willAnswer(invocation -> invocation.getArgument(0));

        LeagueCreateResponse response = leagueService.createLeague(USER_ID, new LeagueCreateRequest("우리 리그"));

        assertThat(response.inviteCode()).isEqualTo("FRESH001");
        verify(inviteCodeGenerator, times(2)).generate();
    }

    @Test
    @DisplayName("5번 연속으로 겹치면 더 시도하지 않고 INTERNAL_ERROR를 던지며, 리그를 저장하지 않는다")
    void failAfterFiveDuplicates() {
        given(inviteCodeGenerator.generate()).willReturn("DUPLICAT");
        given(leagueRepository.existsByInviteCode("DUPLICAT")).willReturn(true);

        assertThatThrownBy(() -> leagueService.createLeague(USER_ID, new LeagueCreateRequest("우리 리그")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INTERNAL_ERROR);

        verify(inviteCodeGenerator, times(LeagueService.MAX_INVITE_CODE_ATTEMPTS)).generate();
        verify(leagueRepository, never()).save(any());
    }
}
