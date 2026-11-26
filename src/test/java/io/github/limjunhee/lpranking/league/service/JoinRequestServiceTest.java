package io.github.limjunhee.lpranking.league.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.dto.JoinRequestResponse;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueJoinRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueMemberResponse;
import io.github.limjunhee.lpranking.league.dto.LeagueSettingsRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueSummaryResponse;
import io.github.limjunhee.lpranking.league.entity.JoinPolicy;
import io.github.limjunhee.lpranking.league.entity.LeagueVisibility;
import io.github.limjunhee.lpranking.league.entity.RankingMode;
import io.github.limjunhee.lpranking.league.repository.JoinRequestRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueUserRepository;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 참가 방식·참가 신청·멤버 목록 (T4-6). 테스트 DB를 쓰고 테스트마다 롤백한다.
 */
@SpringBootTest
@Transactional
class JoinRequestServiceTest {

    @Autowired
    private LeagueService leagueService;
    @Autowired
    private JoinRequestService joinRequestService;
    @Autowired
    private LeagueRepository leagueRepository;
    @Autowired
    private LeagueUserRepository leagueUserRepository;
    @Autowired
    private JoinRequestRepository joinRequestRepository;
    @Autowired
    private UserRepository userRepository;

    private User owner;
    private User applicant;
    private Long approvalId;

    @BeforeEach
    void setUp() {
        owner = saveUser("owner", "리그장");
        applicant = saveUser("applicant", "신청자");
        approvalId = create("승인 리그", LeagueVisibility.PUBLIC, JoinPolicy.APPROVAL);
    }

    private User saveUser(String id, String nickname) {
        return userRepository.save(User.create(id + "@example.com", "not-used", nickname));
    }

    private Long create(String name, LeagueVisibility visibility, JoinPolicy policy) {
        return leagueService.createLeague(owner.getId(),
                new LeagueCreateRequest(name, RankingMode.WEEKLY_GAIN, visibility, policy)).id();
    }

    private boolean isMember(Long leagueId, User user) {
        return leagueUserRepository.existsByLeagueIdAndUserId(leagueId, user.getId());
    }

    // ===== 참가 방식 =====

    @Test
    @DisplayName("참가 방식을 안 보내면 OPEN, 보내면 그대로 저장되고 목록·상세·리그 찾기에 나온다")
    void joinPolicy_savedAndShown() {
        Long openId = leagueService.createLeague(owner.getId(),
                new LeagueCreateRequest("기본", RankingMode.WEEKLY_GAIN, LeagueVisibility.PUBLIC)).id();

        assertThat(leagueRepository.findById(openId).orElseThrow().getJoinPolicy()).isEqualTo(JoinPolicy.OPEN);
        assertThat(leagueService.getLeague(owner.getId(), approvalId).joinPolicy()).isEqualTo(JoinPolicy.APPROVAL);
        assertThat(leagueService.getMyLeagues(owner.getId())).extracting(LeagueSummaryResponse::joinPolicy)
                .containsExactly(JoinPolicy.APPROVAL, JoinPolicy.OPEN);
        assertThat(leagueService.getPublicLeagues(applicant.getId(), "승인", 0).leagues().getFirst().joinPolicy())
                .isEqualTo(JoinPolicy.APPROVAL);
    }

    @Test
    @DisplayName("설정 변경: 참가 방식을 보내면 바뀌고, 빠지면(예전 모양 요청) 지금 값 그대로")
    void settings_joinPolicy() {
        leagueService.updateSettings(owner.getId(), approvalId,
                new LeagueSettingsRequest("승인 리그", RankingMode.WEEKLY_GAIN, LeagueVisibility.PUBLIC));
        assertThat(leagueRepository.findById(approvalId).orElseThrow().getJoinPolicy()).isEqualTo(JoinPolicy.APPROVAL);

        leagueService.updateSettings(owner.getId(), approvalId,
                new LeagueSettingsRequest("승인 리그", RankingMode.WEEKLY_GAIN, LeagueVisibility.PUBLIC, JoinPolicy.OPEN));
        assertThat(leagueRepository.findById(approvalId).orElseThrow().getJoinPolicy()).isEqualTo(JoinPolicy.OPEN);
    }

    @Test
    @DisplayName("승인 후 참가 리그는 바로 참가 403 JOIN_APPROVAL_REQUIRED, 초대 코드로는 바로 들어온다")
    void approvalLeague_directJoinBlocked_inviteCodeAllowed() {
        assertThatThrownBy(() -> leagueService.joinPublicLeague(applicant.getId(), approvalId))
                .extracting("errorCode").isEqualTo(ErrorCode.JOIN_APPROVAL_REQUIRED);

        String code = leagueRepository.findById(approvalId).orElseThrow().getInviteCode();
        leagueService.joinLeague(applicant.getId(), new LeagueJoinRequest(code));
        assertThat(isMember(approvalId, applicant)).isTrue();
    }

    // ===== 신청·취소 =====

    @Test
    @DisplayName("신청하면 대기 목록에 생기고, 신청자에게는 '신청 중'(상세 requestPending, 리그 찾기 requested), 리그장 목록 카드에는 신청 수")
    void request_success() {
        JoinRequestResponse created = joinRequestService.request(applicant.getId(), approvalId);

        assertThat(created.nickname()).isEqualTo("신청자");
        assertThat(created.requestedAt()).isNotNull();
        assertThat(isMember(approvalId, applicant)).isFalse();
        assertThat(leagueService.getLeague(applicant.getId(), approvalId).requestPending()).isTrue();
        assertThat(leagueService.getPublicLeagues(applicant.getId(), null, 0).leagues().getFirst().requested()).isTrue();
        assertThat(leagueService.getMyLeagues(owner.getId()).getFirst().pendingRequestCount()).isEqualTo(1);
        assertThat(joinRequestService.list(owner.getId(), approvalId)).extracting(JoinRequestResponse::userId)
                .containsExactly(applicant.getId());
    }

    @Test
    @DisplayName("신청 거절: 비공개 403, 바로 참가 리그 400, 이미 멤버 409, 이미 신청 409, 없는 리그 404")
    void request_rejected() {
        Long privateId = create("비공개", LeagueVisibility.PRIVATE, JoinPolicy.APPROVAL);
        Long openId = create("바로", LeagueVisibility.PUBLIC, JoinPolicy.OPEN);
        joinRequestService.request(applicant.getId(), approvalId);

        assertThatThrownBy(() -> joinRequestService.request(applicant.getId(), privateId))
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_NOT_PUBLIC);
        assertThatThrownBy(() -> joinRequestService.request(applicant.getId(), openId))
                .extracting("errorCode").isEqualTo(ErrorCode.JOIN_REQUEST_NOT_NEEDED);
        assertThatThrownBy(() -> joinRequestService.request(owner.getId(), approvalId))
                .extracting("errorCode").isEqualTo(ErrorCode.ALREADY_JOINED);
        assertThatThrownBy(() -> joinRequestService.request(applicant.getId(), approvalId))
                .extracting("errorCode").isEqualTo(ErrorCode.ALREADY_REQUESTED);
        assertThatThrownBy(() -> joinRequestService.request(applicant.getId(), approvalId + 999))
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_NOT_FOUND);
    }

    @Test
    @DisplayName("신청 취소: 신청이 지워지고 다시 신청할 수 있다. 신청이 없으면 404")
    void cancel() {
        joinRequestService.request(applicant.getId(), approvalId);

        joinRequestService.cancel(applicant.getId(), approvalId);

        assertThat(joinRequestRepository.existsByLeagueIdAndUserId(approvalId, applicant.getId())).isFalse();
        assertThatThrownBy(() -> joinRequestService.cancel(applicant.getId(), approvalId))
                .extracting("errorCode").isEqualTo(ErrorCode.JOIN_REQUEST_NOT_FOUND);
        assertThat(joinRequestService.request(applicant.getId(), approvalId)).isNotNull();
    }

    // ===== 승인·거절 =====

    @Test
    @DisplayName("승인: 신청자가 멤버가 되고 신청은 사라진다 (목록 카드 신청 수 0)")
    void approve() {
        Long requestId = joinRequestService.request(applicant.getId(), approvalId).requestId();

        joinRequestService.approve(owner.getId(), approvalId, requestId);

        assertThat(isMember(approvalId, applicant)).isTrue();
        assertThat(joinRequestService.list(owner.getId(), approvalId)).isEmpty();
        assertThat(leagueService.getMyLeagues(owner.getId()).getFirst().pendingRequestCount()).isZero();
        assertThat(leagueService.getMyLeagues(applicant.getId())).extracting("id").containsExactly(approvalId);
    }

    @Test
    @DisplayName("거절: 신청만 지워지고 멤버가 되지 않는다. 다시 신청할 수 있다")
    void reject() {
        Long requestId = joinRequestService.request(applicant.getId(), approvalId).requestId();

        joinRequestService.reject(owner.getId(), approvalId, requestId);

        assertThat(isMember(approvalId, applicant)).isFalse();
        assertThat(joinRequestService.list(owner.getId(), approvalId)).isEmpty();
        assertThat(joinRequestService.request(applicant.getId(), approvalId)).isNotNull();
    }

    @Test
    @DisplayName("목록·승인·거절은 리그장만(403), 다른 리그의 신청 id는 404, 없는 리그 404")
    void ownerOnly() {
        Long requestId = joinRequestService.request(applicant.getId(), approvalId).requestId();
        Long otherLeague = create("다른 승인 리그", LeagueVisibility.PUBLIC, JoinPolicy.APPROVAL);

        assertThatThrownBy(() -> joinRequestService.list(applicant.getId(), approvalId))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> joinRequestService.approve(applicant.getId(), approvalId, requestId))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> joinRequestService.reject(applicant.getId(), approvalId, requestId))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> joinRequestService.approve(owner.getId(), otherLeague, requestId))
                .extracting("errorCode").isEqualTo(ErrorCode.JOIN_REQUEST_NOT_FOUND);
        assertThatThrownBy(() -> joinRequestService.list(owner.getId(), approvalId + 999))
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_NOT_FOUND);
        assertThat(isMember(approvalId, applicant)).isFalse();
    }

    @Test
    @DisplayName("신청해 둔 사람이 초대 코드로 들어오면 남은 신청은 지워진다. 그 뒤 승인할 신청도 없다")
    void inviteCodeJoin_removesPendingRequest() {
        joinRequestService.request(applicant.getId(), approvalId);
        String code = leagueRepository.findById(approvalId).orElseThrow().getInviteCode();

        leagueService.joinLeague(applicant.getId(), new LeagueJoinRequest(code));

        assertThat(joinRequestRepository.existsByLeagueIdAndUserId(approvalId, applicant.getId())).isFalse();
        assertThat(joinRequestService.list(owner.getId(), approvalId)).isEmpty();
    }

    @Test
    @DisplayName("승인 후 참가 → 바로 참가로 바꿔도 남은 신청은 그대로(리그장이 처리 가능), 신청자가 바로 참가하면 신청은 사라진다")
    void policyChangedToOpen_pendingKept() {
        Long requestId = joinRequestService.request(applicant.getId(), approvalId).requestId();
        leagueService.updateSettings(owner.getId(), approvalId,
                new LeagueSettingsRequest("승인 리그", RankingMode.WEEKLY_GAIN, LeagueVisibility.PUBLIC, JoinPolicy.OPEN));

        assertThat(joinRequestService.list(owner.getId(), approvalId)).extracting(JoinRequestResponse::requestId)
                .containsExactly(requestId);

        leagueService.joinPublicLeague(applicant.getId(), approvalId);
        assertThat(isMember(approvalId, applicant)).isTrue();
        assertThat(joinRequestService.list(owner.getId(), approvalId)).isEmpty();
    }

    @Test
    @DisplayName("리그를 지우면 남아 있던 신청도 함께 지워진다")
    void deleteLeague_removesRequests() {
        joinRequestService.request(applicant.getId(), approvalId);

        leagueService.deleteLeague(owner.getId(), approvalId);

        assertThat(leagueRepository.existsById(approvalId)).isFalse();
        assertThat(joinRequestRepository.count()).isZero();
    }

    // ===== 멤버 목록 =====

    @Test
    @DisplayName("멤버 목록: 리그장이 맨 위, 나머지는 참가한 순서, 닉네임만. 멤버가 아니면(공개 리그를 둘러봐도) 403")
    void members() {
        Long openId = create("바로 참가", LeagueVisibility.PUBLIC, JoinPolicy.OPEN);
        User second = saveUser("second", "두번째");
        leagueService.joinPublicLeague(applicant.getId(), openId);
        leagueService.joinPublicLeague(second.getId(), openId);
        User visitor = saveUser("visitor", "구경꾼");

        List<LeagueMemberResponse> members = leagueService.getMembers(second.getId(), openId);

        assertThat(members).extracting(LeagueMemberResponse::nickname).containsExactly("리그장", "신청자", "두번째");
        assertThat(members).extracting(LeagueMemberResponse::owner).containsExactly(true, false, false);
        assertThat(members.getFirst().joinedAt()).isNotNull();
        assertThatThrownBy(() -> leagueService.getMembers(visitor.getId(), openId))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_MEMBER);
        assertThatThrownBy(() -> leagueService.getMembers(visitor.getId(), openId + 999))
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_NOT_FOUND);
    }
}
