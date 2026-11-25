package io.github.limjunhee.lpranking.league.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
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
import io.github.limjunhee.lpranking.league.repository.LeagueMemberCount;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerCount;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueUserRepository;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 리그 생성·참가·목록·상세·삭제 (명세 §8.2).
 * 권한 검사(리그 멤버인지, 리그장인지)는 컨트롤러가 아니라 이 서비스에서 한다 (명세 §3).
 * 컨트롤러를 거치지 않는 호출(다른 서비스, 테스트)에서도 같은 규칙이 지켜지게 하기 위해서다.
 *
 * 플레이어 등록·해제는 LeaguePlayerService(T1-6)가 하고, 여기서는 상세·목록에 플레이어 정보를 보여 주기만 한다.
 */
@Service
@Transactional(readOnly = true)
public class LeagueService {

    /** 초대 코드가 기존 코드와 겹칠 때 다시 만드는 최대 횟수 (명세 §6.2) */
    static final int MAX_INVITE_CODE_ATTEMPTS = 5;

    private final LeagueRepository leagueRepository;
    private final LeagueUserRepository leagueUserRepository;
    private final LeaguePlayerRepository leaguePlayerRepository;
    private final UserRepository userRepository;
    private final InviteCodeGenerator inviteCodeGenerator;
    private final int maxOwnedLeagues;

    public LeagueService(
            LeagueRepository leagueRepository,
            LeagueUserRepository leagueUserRepository,
            LeaguePlayerRepository leaguePlayerRepository,
            UserRepository userRepository,
            InviteCodeGenerator inviteCodeGenerator,
            @Value("${lpranking.league.max-owned-leagues}") int maxOwnedLeagues) {
        this.leagueRepository = leagueRepository;
        this.leagueUserRepository = leagueUserRepository;
        this.leaguePlayerRepository = leaguePlayerRepository;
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

        League league = leagueRepository.save(League.create(request.name(), createUniqueInviteCode(), owner,
                request.rankingModeOrDefault(), request.visibilityOrDefault()));
        leagueUserRepository.save(LeagueUser.of(league, owner, LeagueRole.OWNER));

        return new LeagueCreateResponse(league.getId(), league.getName(), league.getRankingMode(),
                league.getVisibility(), league.getInviteCode(), true, 1, 0);
    }

    /**
     * 초대 코드로 참가: 코드로 리그 찾기 → 이미 참가했는지 확인 → MEMBER로 등록 → 리그 상세 응답.
     * 없는 코드는 404(INVALID_INVITE_CODE), 이미 참가한 리그(리그장 포함)는 409(ALREADY_JOINED) (명세 §8.2).
     * 리그 참가 회원 수는 제한하지 않는다 (명세의 20명은 플레이어 수 제한이다).
     */
    @Transactional
    public LeagueDetailResponse joinLeague(Long userId, LeagueJoinRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));

        League league = leagueRepository.findByInviteCode(normalizeInviteCode(request.inviteCode()))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_INVITE_CODE));

        if (leagueUserRepository.existsByLeagueIdAndUserId(league.getId(), userId)) {
            throw new BusinessException(ErrorCode.ALREADY_JOINED);
        }
        try {
            // saveAndFlush: INSERT를 바로 실행해서, UNIQUE 제약 위반을 이 자리에서 잡을 수 있게 한다.
            leagueUserRepository.saveAndFlush(LeagueUser.of(league, user, LeagueRole.MEMBER));
        } catch (DataIntegrityViolationException e) {
            // 같은 사람이 참가 버튼을 빠르게 두 번 누르면 두 요청이 모두 위의 확인을 통과할 수 있다.
            // 최종 방어선은 DB의 UNIQUE 제약(uk_league_users_league_user)이고, 그 위반도 같은 409로 응답한다.
            throw new BusinessException(ErrorCode.ALREADY_JOINED);
        }

        return toDetailResponse(league, userId);
    }

    /**
     * 내 리그 목록: 내가 참가한 리그(리그장인 리그 포함).
     * 쿼리 3번으로 끝난다: ① 참가 기록 + 리그(join fetch) ② 리그별 회원 수 ③ 리그별 플레이어 수 (②③은 GROUP BY).
     * 리그가 몇 개든 쿼리 수가 늘지 않는다 (N+1 방지).
     */
    public List<LeagueSummaryResponse> getMyLeagues(Long userId) {
        List<League> leagues = leagueUserRepository.findAllWithLeagueByUserId(userId).stream()
                .map(LeagueUser::getLeague)
                .toList();
        if (leagues.isEmpty()) {
            return List.of();
        }

        List<Long> leagueIds = leagues.stream().map(League::getId).toList();
        Map<Long, Long> memberCounts = leagueUserRepository.countMembersByLeagueIds(leagueIds).stream()
                .collect(Collectors.toMap(LeagueMemberCount::leagueId, LeagueMemberCount::memberCount));
        // 플레이어가 한 명도 없는 리그는 GROUP BY 결과에 없으므로 0으로 채운다
        Map<Long, Long> playerCounts = leaguePlayerRepository.countPlayersByLeagueIds(leagueIds).stream()
                .collect(Collectors.toMap(LeaguePlayerCount::leagueId, LeaguePlayerCount::playerCount));

        return leagues.stream()
                .map(league -> new LeagueSummaryResponse(
                        league.getId(),
                        league.getName(),
                        league.getRankingMode(),
                        league.getVisibility(),
                        league.isOwnedBy(userId),
                        memberCounts.getOrDefault(league.getId(), 0L),
                        playerCounts.getOrDefault(league.getId(), 0L)))
                .toList();
    }

    /**
     * 리그 상세: 리그 멤버만 볼 수 있다.
     * 없는 리그는 404(LEAGUE_NOT_FOUND), 멤버가 아니면 403(NOT_LEAGUE_MEMBER) (명세 §8.2, §8.5).
     */
    public LeagueDetailResponse getLeague(Long userId, Long leagueId) {
        League league = findLeague(leagueId);
        if (!leagueUserRepository.existsByLeagueIdAndUserId(leagueId, userId)) {
            throw new BusinessException(ErrorCode.NOT_LEAGUE_MEMBER);
        }

        return toDetailResponse(league, userId);
    }

    /** 리그 상세 응답 (상세 API와 참가 API가 같은 모양을 쓴다, 명세 §8.2) */
    private LeagueDetailResponse toDetailResponse(League league, Long userId) {
        List<LeaguePlayerResponse> players = leaguePlayerRepository.findAllWithPlayerByLeagueId(league.getId()).stream()
                .map(LeaguePlayer::getPlayer)
                .sorted(Player.riotIdOrder())
                .map(player -> new LeaguePlayerResponse(player.getId(), player.getRiotId()))
                .toList();

        return new LeagueDetailResponse(
                league.getId(),
                league.getName(),
                league.getRankingMode(),
                league.getVisibility(),
                league.getInviteCode(),
                league.isOwnedBy(userId),
                leagueUserRepository.countByLeagueId(league.getId()),
                players);
    }

    /**
     * 리그 설정 변경 (T4-4): 이름·랭킹 방식·공개 여부. 리그장만 가능하고, 바뀐 리그 상세를 돌려준다.
     * 없는 리그 404(LEAGUE_NOT_FOUND), 리그장이 아니면 멤버든 아니든 403(NOT_LEAGUE_OWNER).
     * 랭킹 방식을 바꿔도 기록은 그대로이고 정렬만 바뀐다. 공개 → 비공개로 바꿔도 이미 들어온 멤버는 그대로다.
     */
    @Transactional
    public LeagueDetailResponse updateSettings(Long userId, Long leagueId, LeagueSettingsRequest request) {
        League league = findLeague(leagueId);
        if (!league.isOwnedBy(userId)) {
            throw new BusinessException(ErrorCode.NOT_LEAGUE_OWNER);
        }

        league.updateSettings(request.name(), request.rankingMode(), request.visibility());
        return toDetailResponse(league, userId);
    }

    /**
     * 리그 삭제: 리그장만 가능. 등록 플레이어 기록(league_players) → 참가 회원 기록(league_users) → 리그 순서로 지운다.
     * (외래 키 때문에 리그를 먼저 지우면 실패한다. Player와 랭크 기록은 다른 리그에서 쓸 수 있으므로 남긴다)
     * 리그장이 아니면 멤버든 아니든 403(NOT_LEAGUE_OWNER).
     */
    @Transactional
    public void deleteLeague(Long userId, Long leagueId) {
        League league = findLeague(leagueId);
        if (!league.isOwnedBy(userId)) {
            throw new BusinessException(ErrorCode.NOT_LEAGUE_OWNER);
        }

        leaguePlayerRepository.deleteAllByLeagueId(leagueId);
        leagueUserRepository.deleteAllByLeagueId(leagueId);
        // 위 DELETE가 영속성 컨텍스트를 비워서 league는 더 이상 관리 대상이 아니다. id로 다시 찾아서 지운다.
        leagueRepository.deleteById(leagueId);
    }

    /**
     * 사용자가 입력한 초대 코드를 저장 형식(대문자+숫자)에 맞춘다: 앞뒤 공백을 지우고 대문자로 바꾼다.
     * 복사·붙여 넣기에서 생기는 공백이나 소문자 입력 때문에 맞는 코드가 404가 되지 않게 하기 위해서다.
     * Locale.ROOT: 터키어 같은 일부 언어 설정에서는 "i"가 "I"가 아닌 다른 글자로 바뀌기 때문에 고정한다.
     */
    private static String normalizeInviteCode(String inviteCode) {
        return inviteCode.strip().toUpperCase(Locale.ROOT);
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
