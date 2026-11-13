package io.github.limjunhee.lpranking.league.service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateResponse;
import io.github.limjunhee.lpranking.league.dto.LeagueDetailResponse;
import io.github.limjunhee.lpranking.league.dto.LeagueSummaryResponse;
import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.entity.LeagueRole;
import io.github.limjunhee.lpranking.league.entity.LeagueUser;
import io.github.limjunhee.lpranking.league.repository.LeagueMemberCount;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueUserRepository;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 리그 생성·목록·상세·삭제 (명세 §8.2).
 * 권한 검사(리그 멤버인지, 리그장인지)는 컨트롤러가 아니라 이 서비스에서 한다 (명세 §3).
 * 컨트롤러를 거치지 않는 호출(다른 서비스, 테스트)에서도 같은 규칙이 지켜지게 하기 위해서다.
 *
 * 플레이어 관련 값(playerCount, players)은 플레이어 등록(T1-6)이 생길 때까지 0과 빈 목록이다.
 */
@Service
@Transactional(readOnly = true)
public class LeagueService {

    /** 초대 코드가 기존 코드와 겹칠 때 다시 만드는 최대 횟수 (명세 §6.2) */
    static final int MAX_INVITE_CODE_ATTEMPTS = 5;

    private final LeagueRepository leagueRepository;
    private final LeagueUserRepository leagueUserRepository;
    private final UserRepository userRepository;
    private final InviteCodeGenerator inviteCodeGenerator;
    private final int maxOwnedLeagues;

    public LeagueService(
            LeagueRepository leagueRepository,
            LeagueUserRepository leagueUserRepository,
            UserRepository userRepository,
            InviteCodeGenerator inviteCodeGenerator,
            @Value("${lpranking.league.max-owned-leagues}") int maxOwnedLeagues) {
        this.leagueRepository = leagueRepository;
        this.leagueUserRepository = leagueUserRepository;
        this.userRepository = userRepository;
        this.inviteCodeGenerator = inviteCodeGenerator;
        this.maxOwnedLeagues = maxOwnedLeagues;
    }

    /**
     * 리그 생성: 생성 개수 확인 → 초대 코드 생성 → 리그 저장 → 만든 사람을 OWNER로 등록.
     */
    @Transactional
    public LeagueCreateResponse createLeague(Long userId, LeagueCreateRequest request) {
        // 토큰은 유효한데 회원이 사라진 경우(탈퇴 등)는 /me와 같이 로그인 안 된 것으로 본다
        User owner = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));

        if (leagueRepository.countByOwnerId(userId) >= maxOwnedLeagues) {
            throw new BusinessException(ErrorCode.LEAGUE_LIMIT_EXCEEDED);
        }

        League league = leagueRepository.save(League.create(request.name(), createUniqueInviteCode(), owner));
        leagueUserRepository.save(LeagueUser.of(league, owner, LeagueRole.OWNER));

        return new LeagueCreateResponse(league.getId(), league.getName(), league.getInviteCode(), true, 1, 0);
    }

    /**
     * 내 리그 목록: 내가 참가한 리그(리그장인 리그 포함).
     * 쿼리 2번으로 끝난다: ① 참가 기록 + 리그(join fetch) ② 리그별 회원 수(GROUP BY).
     */
    public List<LeagueSummaryResponse> getMyLeagues(Long userId) {
        List<League> leagues = leagueUserRepository.findAllWithLeagueByUserId(userId).stream()
                .map(LeagueUser::getLeague)
                .toList();
        if (leagues.isEmpty()) {
            return List.of();
        }

        Map<Long, Long> memberCounts = leagueUserRepository
                .countMembersByLeagueIds(leagues.stream().map(League::getId).toList()).stream()
                .collect(Collectors.toMap(LeagueMemberCount::leagueId, LeagueMemberCount::memberCount));

        return leagues.stream()
                .map(league -> new LeagueSummaryResponse(
                        league.getId(),
                        league.getName(),
                        league.isOwnedBy(userId),
                        memberCounts.getOrDefault(league.getId(), 0L),
                        0))
                .toList();
    }

    /**
     * 리그 상세: 리그 멤버만 볼 수 있다.
     * 없는 리그는 404(LEAGUE_NOT_FOUND), 멤버가 아니면 403(NOT_LEAGUE_MEMBER) (명세 §8.2, §8.5).
     */
    public LeagueDetailResponse getLeague(Long userId, Long leagueId) {
        League league = findLeague(leagueId);
        if (leagueUserRepository.findByLeagueIdAndUserId(leagueId, userId).isEmpty()) {
            throw new BusinessException(ErrorCode.NOT_LEAGUE_MEMBER);
        }

        return new LeagueDetailResponse(
                league.getId(),
                league.getName(),
                league.getInviteCode(),
                league.isOwnedBy(userId),
                leagueUserRepository.countByLeagueId(leagueId),
                List.of());
    }

    /**
     * 리그 삭제: 리그장만 가능. 참가 회원 기록(league_users)을 먼저 지운 뒤 리그를 지운다.
     * (외래 키 때문에 리그를 먼저 지우면 실패한다. 리그에 등록된 플레이어(league_players) 삭제는 T1-6에서 추가)
     * 리그장이 아니면 멤버든 아니든 403(NOT_LEAGUE_OWNER).
     */
    @Transactional
    public void deleteLeague(Long userId, Long leagueId) {
        League league = findLeague(leagueId);
        if (!league.isOwnedBy(userId)) {
            throw new BusinessException(ErrorCode.NOT_LEAGUE_OWNER);
        }

        leagueUserRepository.deleteAllByLeagueId(leagueId);
        // 위 DELETE가 영속성 컨텍스트를 비워서 league는 더 이상 관리 대상이 아니다. id로 다시 찾아서 지운다.
        leagueRepository.deleteById(leagueId);
    }

    private League findLeague(Long leagueId) {
        return leagueRepository.findById(leagueId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LEAGUE_NOT_FOUND));
    }

    /**
     * 기존 리그와 겹치지 않는 초대 코드를 만든다. 겹치면 다시 만들고, 최대 5번까지 시도한다 (명세 §6.2).
     * 5번 연속으로 겹치는 일은 사실상 없다(경우의 수 약 2.8조). 그래도 생기면 생성기 문제로 보고 500으로 응답한다.
     *
     * 동시에 두 리그가 같은 코드를 받는 경우는 이 확인을 둘 다 통과할 수 있지만, 확률이 매우 낮아서
     * 최종 방어선인 DB UNIQUE 제약(uk_leagues_invite_code)에 맡긴다.
     */
    private String createUniqueInviteCode() {
        for (int attempt = 0; attempt < MAX_INVITE_CODE_ATTEMPTS; attempt++) {
            String code = inviteCodeGenerator.generate();
            if (!leagueRepository.existsByInviteCode(code)) {
                return code;
            }
        }
        throw new BusinessException(ErrorCode.INTERNAL_ERROR);
    }
}
