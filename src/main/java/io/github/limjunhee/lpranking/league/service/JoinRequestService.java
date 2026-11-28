package io.github.limjunhee.lpranking.league.service;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.dto.JoinRequestResponse;
import io.github.limjunhee.lpranking.league.entity.JoinRequest;
import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.entity.LeagueRole;
import io.github.limjunhee.lpranking.league.entity.LeagueUser;
import io.github.limjunhee.lpranking.league.repository.JoinRequestRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueUserRepository;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 공개 리그 참가 신청 (T4-6, "승인 후 참가" 리그).
 * - 신청·취소는 신청한 사람이, 목록·승인·거절은 리그장만 한다 (권한은 컨트롤러가 아니라 여기서 확인, 명세 §3)
 * - 남는 것은 "대기 중인 신청"뿐이다: 승인하면 멤버로 만들고 신청을 지우고, 거절·취소해도 지운다(다시 신청 가능, 사용자 결정)
 * - 초대 코드로 들어오면 신청 없이 바로 들어온다(LeagueService.joinLeague). 그때 남은 신청은 지운다
 */
@Service
@Transactional(readOnly = true)
public class JoinRequestService {

    private final LeagueRepository leagueRepository;
    private final LeagueUserRepository leagueUserRepository;
    private final JoinRequestRepository joinRequestRepository;
    private final UserRepository userRepository;
    private final LeagueBanService leagueBanService;

    public JoinRequestService(LeagueRepository leagueRepository, LeagueUserRepository leagueUserRepository,
            JoinRequestRepository joinRequestRepository, UserRepository userRepository,
            LeagueBanService leagueBanService) {
        this.leagueRepository = leagueRepository;
        this.leagueUserRepository = leagueUserRepository;
        this.joinRequestRepository = joinRequestRepository;
        this.userRepository = userRepository;
        this.leagueBanService = leagueBanService;
    }

    /**
     * 참가 신청. 공개이면서 승인 후 참가인 리그만.
     * 없는 리그 404, 비공개 403(LEAGUE_NOT_PUBLIC), 바로 참가 리그 400(JOIN_REQUEST_NOT_NEEDED),
     * 이미 멤버 409(ALREADY_JOINED), 이미 신청함 409(ALREADY_REQUESTED). 동시 클릭은 UNIQUE 제약으로 409.
     */
    @Transactional
    public JoinRequestResponse request(Long userId, Long leagueId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        League league = findLeague(leagueId);
        if (!league.isPublic()) {
            throw new BusinessException(ErrorCode.LEAGUE_NOT_PUBLIC);
        }
        if (!league.requiresApproval()) {
            throw new BusinessException(ErrorCode.JOIN_REQUEST_NOT_NEEDED);
        }
        // 차단된 사람은 신청도 할 수 없다 (T4-11, 403 BANNED_FROM_LEAGUE)
        leagueBanService.requireNotBanned(leagueId, userId);
        if (leagueUserRepository.existsByLeagueIdAndUserId(leagueId, userId)) {
            throw new BusinessException(ErrorCode.ALREADY_JOINED);
        }
        if (joinRequestRepository.existsByLeagueIdAndUserId(leagueId, userId)) {
            throw new BusinessException(ErrorCode.ALREADY_REQUESTED);
        }
        try {
            JoinRequest saved = joinRequestRepository.saveAndFlush(JoinRequest.of(league, user));
            return toResponse(saved);
        } catch (DataIntegrityViolationException e) {
            // 신청 버튼을 빠르게 두 번 눌러 둘 다 위 확인을 통과한 경우: 최종 방어선은 UNIQUE(uk_league_join_requests_league_user)
            throw new BusinessException(ErrorCode.ALREADY_REQUESTED);
        }
    }

    /** 내 신청 취소. 신청이 없으면 404(JOIN_REQUEST_NOT_FOUND) */
    @Transactional
    public void cancel(Long userId, Long leagueId) {
        JoinRequest request = joinRequestRepository.findByLeagueIdAndUserId(leagueId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.JOIN_REQUEST_NOT_FOUND));
        joinRequestRepository.delete(request);
    }

    /** 대기 중인 신청 목록 (리그장만, 먼저 신청한 순서). 없는 리그 404, 리그장이 아니면 403 */
    public List<JoinRequestResponse> list(Long userId, Long leagueId) {
        requireOwner(userId, leagueId);
        return joinRequestRepository.findAllWithUserByLeagueId(leagueId).stream()
                .map(JoinRequestService::toResponse)
                .toList();
    }

    /**
     * 승인 (리그장만): 신청자를 MEMBER로 넣고 신청을 지운다.
     * 그사이 초대 코드 등으로 이미 멤버가 됐으면 신청만 지운다(같은 결과라 오류로 보지 않음).
     * 없는 리그 404, 리그장이 아니면 403, 이 리그의 신청이 아니면 404(JOIN_REQUEST_NOT_FOUND).
     * 참가 방식을 바꾼 뒤나 비공개로 바꾼 뒤에도 남은 신청은 처리할 수 있다.
     */
    @Transactional
    public void approve(Long userId, Long leagueId, Long requestId) {
        League league = requireOwner(userId, leagueId);
        JoinRequest request = findRequest(leagueId, requestId);
        User applicant = request.getUser();
        if (!leagueUserRepository.existsByLeagueIdAndUserId(leagueId, applicant.getId())) {
            try {
                leagueUserRepository.saveAndFlush(LeagueUser.of(league, applicant, LeagueRole.MEMBER));
            } catch (DataIntegrityViolationException e) {
                // 거의 동시에 다른 경로로 들어온 경우: 이미 멤버이므로 그대로 진행
            }
        }
        joinRequestRepository.delete(request);
    }

    /** 거절 (리그장만): 신청을 지운다. 신청자는 다시 신청할 수 있다. 오류는 승인과 같다 */
    @Transactional
    public void reject(Long userId, Long leagueId, Long requestId) {
        requireOwner(userId, leagueId);
        joinRequestRepository.delete(findRequest(leagueId, requestId));
    }

    private League requireOwner(Long userId, Long leagueId) {
        League league = findLeague(leagueId);
        if (!league.isOwnedBy(userId)) {
            throw new BusinessException(ErrorCode.NOT_LEAGUE_OWNER);
        }
        return league;
    }

    private League findLeague(Long leagueId) {
        return leagueRepository.findById(leagueId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LEAGUE_NOT_FOUND));
    }

    /** 다른 리그의 신청 id로 승인·거절하지 못하게 리그도 함께 확인한다 */
    private JoinRequest findRequest(Long leagueId, Long requestId) {
        return joinRequestRepository.findByIdAndLeagueId(requestId, leagueId)
                .orElseThrow(() -> new BusinessException(ErrorCode.JOIN_REQUEST_NOT_FOUND));
    }

    private static JoinRequestResponse toResponse(JoinRequest request) {
        return new JoinRequestResponse(request.getId(), request.getUser().getId(), request.getUser().getNickname(),
                request.getRequestedAt());
    }
}
