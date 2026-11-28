package io.github.limjunhee.lpranking.league.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.dto.InviteCodeResponse;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateResponse;
import io.github.limjunhee.lpranking.league.dto.LeagueDetailResponse;
import io.github.limjunhee.lpranking.league.dto.LeagueJoinRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueMemberResponse;
import io.github.limjunhee.lpranking.league.dto.LeaguePlayerResponse;
import io.github.limjunhee.lpranking.league.dto.LeagueSettingsRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueSummaryResponse;
import io.github.limjunhee.lpranking.league.dto.PublicLeaguePageResponse;
import io.github.limjunhee.lpranking.league.dto.PublicLeagueResponse;
import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.entity.LeaguePlayer;
import io.github.limjunhee.lpranking.league.entity.LeagueRole;
import io.github.limjunhee.lpranking.league.entity.LeagueUser;
import io.github.limjunhee.lpranking.league.entity.LeagueVisibility;
import io.github.limjunhee.lpranking.league.repository.JoinRequestCount;
import io.github.limjunhee.lpranking.league.repository.JoinRequestRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueMemberCount;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerCount;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueUserRepository;
import io.github.limjunhee.lpranking.ranking.service.WeeklyResultService;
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

    /** 리그 찾기 한 페이지의 리그 수 (T4-5) */
    public static final int PUBLIC_PAGE_SIZE = 20;

    /** 리그 찾기 정렬: 최신순(만든 시각 → 같으면 id) (T4-5) */
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final LeagueRepository leagueRepository;
    private final LeagueUserRepository leagueUserRepository;
    private final LeaguePlayerRepository leaguePlayerRepository;
    private final UserRepository userRepository;
    private final InviteCodeGenerator inviteCodeGenerator;
    private final LeagueAccessChecker leagueAccessChecker;
    private final JoinRequestRepository joinRequestRepository;
    private final LeagueBanService leagueBanService;
    private final WeeklyResultService weeklyResultService;
    private final int maxOwnedLeagues;

    public LeagueService(
            LeagueRepository leagueRepository,
            LeagueUserRepository leagueUserRepository,
            LeaguePlayerRepository leaguePlayerRepository,
            UserRepository userRepository,
            InviteCodeGenerator inviteCodeGenerator,
            LeagueAccessChecker leagueAccessChecker,
            JoinRequestRepository joinRequestRepository,
            LeagueBanService leagueBanService,
            WeeklyResultService weeklyResultService,
            @Value("${lpranking.league.max-owned-leagues}") int maxOwnedLeagues) {
        this.leagueRepository = leagueRepository;
        this.leagueUserRepository = leagueUserRepository;
        this.leaguePlayerRepository = leaguePlayerRepository;
        this.userRepository = userRepository;
        this.inviteCodeGenerator = inviteCodeGenerator;
        this.leagueAccessChecker = leagueAccessChecker;
        this.joinRequestRepository = joinRequestRepository;
        this.leagueBanService = leagueBanService;
        this.weeklyResultService = weeklyResultService;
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
                request.rankingModeOrDefault(), request.visibilityOrDefault(), request.joinPolicyOrDefault()));
        leagueUserRepository.save(LeagueUser.of(league, owner, LeagueRole.OWNER));

        return new LeagueCreateResponse(league.getId(), league.getName(), league.getRankingMode(),
                league.getVisibility(), league.getJoinPolicy(), league.getInviteCode(), true, 1, 0);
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

        // 차단된 사람은 초대 코드를 알아도 들어올 수 없다 (T4-11, 403 BANNED_FROM_LEAGUE)
        leagueBanService.requireNotBanned(league.getId(), userId);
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
        // 참가 신청을 해 둔 뒤 초대 코드로 들어온 경우, 남은 신청은 지운다 (T4-6)
        removePendingRequest(league.getId(), userId);

        return toDetailResponse(league, userId, true);
    }

    /**
     * 공개 리그 바로 참가 (T4-5): 초대 코드 없이 "참가하기"로 들어온다. 공개(PUBLIC) 리그만.
     * 없는 리그 404, 비공개 403(LEAGUE_NOT_PUBLIC, 초대 코드로 참가), 이미 멤버 409(ALREADY_JOINED),
     * 승인 후 참가 리그 403(JOIN_APPROVAL_REQUIRED, 참가 신청으로, T4-6).
     * 동시 클릭은 초대 코드 참가와 같이 UNIQUE 제약을 최종 방어선으로 409로 바꾼다.
     */
    @Transactional
    public LeagueDetailResponse joinPublicLeague(Long userId, Long leagueId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        League league = findLeague(leagueId);
        if (!league.isPublic()) {
            throw new BusinessException(ErrorCode.LEAGUE_NOT_PUBLIC);
        }
        leagueBanService.requireNotBanned(leagueId, userId);
        if (leagueUserRepository.existsByLeagueIdAndUserId(leagueId, userId)) {
            throw new BusinessException(ErrorCode.ALREADY_JOINED);
        }
        // 승인 후 참가 리그는 바로 들어올 수 없다 (T4-6): 참가 신청 → 리그장 승인
        if (league.requiresApproval()) {
            throw new BusinessException(ErrorCode.JOIN_APPROVAL_REQUIRED);
        }
        try {
            leagueUserRepository.saveAndFlush(LeagueUser.of(league, user, LeagueRole.MEMBER));
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.ALREADY_JOINED);
        }
        // 승인 후 참가였다가 바로 참가로 바뀐 리그라면 남아 있던 신청을 지운다 (T4-6)
        removePendingRequest(leagueId, userId);

        return toDetailResponse(league, userId, true);
    }

    /**
     * 리그 나가기 (T4-5): 멤버가 스스로 나간다. 참가 기록만 지우고, 그 사람이 등록한 Riot ID는 리그에 남긴다
     * (다른 멤버의 순위표를 망치지 않게. league_players.added_by가 그 회원을 계속 가리켜도 회원은 남아 있으므로 문제없다).
     * 리그장은 나갈 수 없다(400 OWNER_CANNOT_LEAVE, 리그 삭제만). 멤버가 아니면 403, 없는 리그 404.
     */
    @Transactional
    public void leaveLeague(Long userId, Long leagueId) {
        League league = findLeague(leagueId);
        if (league.isOwnedBy(userId)) {
            throw new BusinessException(ErrorCode.OWNER_CANNOT_LEAVE);
        }
        LeagueUser membership = leagueUserRepository.findByLeagueIdAndUserId(leagueId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_LEAGUE_MEMBER));
        leagueUserRepository.delete(membership);
    }

    /**
     * 멤버 내보내기 (T4-7): 리그장이 다른 멤버를 리그에서 뺀다. 나가기(T4-5)와 같이 참가 기록만 지우고,
     * 그 사람이 등록한 Riot ID는 리그에 남긴다(다른 멤버의 순위표 유지. 필요하면 리그장이 순위표에서 따로 삭제).
     * ban=false면 다시 들어오는 것은 막지 않는다(초대 코드·바로 참가·참가 신청 모두 지금 규칙 그대로).
     * ban=true면 차단까지 건다(T4-11): 차단 해제 전까지 초대 코드·바로 참가·참가 신청 모두 403.
     * 없는 리그 404, 리그장이 아니면 403(NOT_LEAGUE_OWNER), 리그장 자신은 400(CANNOT_KICK_OWNER, 리그 삭제만),
     * 그 회원이 멤버가 아니면 404(MEMBER_NOT_FOUND).
     */
    @Transactional
    public void kickMember(Long userId, Long leagueId, Long targetUserId, boolean ban) {
        League league = findLeague(leagueId);
        if (!league.isOwnedBy(userId)) {
            throw new BusinessException(ErrorCode.NOT_LEAGUE_OWNER);
        }
        if (league.isOwnedBy(targetUserId)) {
            throw new BusinessException(ErrorCode.CANNOT_KICK_OWNER);
        }
        LeagueUser membership = leagueUserRepository.findByLeagueIdAndUserId(leagueId, targetUserId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        leagueUserRepository.delete(membership);
        if (ban) {
            leagueBanService.ban(league, membership.getUser());
            removePendingRequest(leagueId, targetUserId);
        }
    }

    /**
     * 초대 코드 새로 만들기 (T4-12): 리그장이 코드를 바꿔 예전 코드로는 들어올 수 없게 한다(예전 코드는 그냥 "없는 코드" 404).
     * 새 코드는 리그 생성과 같은 방법(createUniqueInviteCode)으로 만든다. 지금 코드도 DB에 있으므로 같은 값은 다시 나오지 않는다.
     * 이미 들어온 멤버·대기 중인 참가 신청·차단은 그대로. 없는 리그 404, 리그장이 아니면 403(NOT_LEAGUE_OWNER).
     */
    @Transactional
    public InviteCodeResponse regenerateInviteCode(Long userId, Long leagueId) {
        League league = findLeague(leagueId);
        if (!league.isOwnedBy(userId)) {
            throw new BusinessException(ErrorCode.NOT_LEAGUE_OWNER);
        }
        league.changeInviteCode(createUniqueInviteCode());
        return new InviteCodeResponse(league.getInviteCode());
    }

    /**
     * 리그장 넘기기 (T4-9): 리그장이 다른 멤버에게 리그장을 넘긴다. 예전 리그장은 일반 멤버로 남는다(원하면 그다음에 나가기).
     * leagues.owner_id와 함께 두 사람의 league_users.role(OWNER/MEMBER)도 바꿔 데이터가 어긋나지 않게 한다.
     * 초대 코드·등록된 Riot ID·대기 중인 참가 신청은 그대로(신청은 새 리그장이 처리).
     * 없는 리그 404, 리그장이 아니면 403(NOT_LEAGUE_OWNER), 자기 자신 400(ALREADY_OWNER),
     * 받는 사람이 멤버가 아니면 404(MEMBER_NOT_FOUND), 받는 사람이 이미 리그장인 리그가 최대 개수(5)면
     * 400(TRANSFER_TARGET_LEAGUE_LIMIT) — 넘기기로 "1인 최대 5개" 제한을 우회하지 못하게.
     */
    @Transactional
    public void transferOwnership(Long userId, Long leagueId, Long targetUserId) {
        League league = findLeague(leagueId);
        if (!league.isOwnedBy(userId)) {
            throw new BusinessException(ErrorCode.NOT_LEAGUE_OWNER);
        }
        if (league.isOwnedBy(targetUserId)) {
            throw new BusinessException(ErrorCode.ALREADY_OWNER);
        }
        LeagueUser target = leagueUserRepository.findByLeagueIdAndUserId(leagueId, targetUserId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        if (leagueRepository.countByOwnerId(targetUserId) >= maxOwnedLeagues) {
            throw new BusinessException(ErrorCode.TRANSFER_TARGET_LEAGUE_LIMIT);
        }
        leagueUserRepository.findByLeagueIdAndUserId(leagueId, userId)
                .ifPresent(previous -> previous.changeRole(LeagueRole.MEMBER));
        target.changeRole(LeagueRole.OWNER);
        league.transferOwnership(target.getUser());
    }

    /**
     * 공개 리그 목록 (T4-5 리그 찾기): 최신순, 한 페이지 20개, 이름 검색(포함, 대소문자 무시, 앞뒤 공백 무시).
     * 쿼리 수는 리그 수와 관계없다: ① 리그 + 리그장(join fetch, 페이지) ② 전체 개수 ③ 회원 수 ④ 플레이어 수 ⑤ 내가 참가한 리그
     * ⑥ 내가 신청해 둔 리그(T4-6).
     * 검색어의 %, _ 는 "아무 글자"가 아니라 글자 그대로 찾는다.
     */
    public PublicLeaguePageResponse getPublicLeagues(Long userId, String query, int page) {
        String keyword = query == null ? "" : query.strip();
        Page<League> result = leagueRepository.findAllByVisibilityAndNameLike(LeagueVisibility.PUBLIC,
                "%" + escapeLike(keyword) + "%", PageRequest.of(page, PUBLIC_PAGE_SIZE, NEWEST_FIRST));

        List<League> leagues = result.getContent();
        List<PublicLeagueResponse> rows = List.of();
        if (!leagues.isEmpty()) {
            List<Long> leagueIds = leagues.stream().map(League::getId).toList();
            Map<Long, Long> memberCounts = leagueUserRepository.countMembersByLeagueIds(leagueIds).stream()
                    .collect(Collectors.toMap(LeagueMemberCount::leagueId, LeagueMemberCount::memberCount));
            Map<Long, Long> playerCounts = leaguePlayerRepository.countPlayersByLeagueIds(leagueIds).stream()
                    .collect(Collectors.toMap(LeaguePlayerCount::leagueId, LeaguePlayerCount::playerCount));
            Set<Long> joined = Set.copyOf(leagueUserRepository.findJoinedLeagueIds(userId, leagueIds));
            Set<Long> requested = Set.copyOf(joinRequestRepository.findRequestedLeagueIds(userId, leagueIds));

            rows = leagues.stream()
                    .map(league -> new PublicLeagueResponse(
                            league.getId(),
                            league.getName(),
                            league.getRankingMode(),
                            league.getJoinPolicy(),
                            league.getOwner().getNickname(),
                            memberCounts.getOrDefault(league.getId(), 0L),
                            playerCounts.getOrDefault(league.getId(), 0L),
                            league.getCreatedAt(),
                            joined.contains(league.getId()),
                            requested.contains(league.getId())))
                    .toList();
        }
        return new PublicLeaguePageResponse(rows, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    /** LIKE 패턴의 특수 글자를 글자 그대로 찾게 '!'를 앞에 붙인다 (저장소 쿼리의 escape '!'와 짝) */
    static String escapeLike(String keyword) {
        return keyword.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    /**
     * 내 리그 목록: 내가 참가한 리그(리그장인 리그 포함).
     * 쿼리 3번으로 끝난다: ① 참가 기록 + 리그(join fetch) ② 리그별 회원 수 ③ 리그별 플레이어 수 (②③은 GROUP BY).
     * 내가 리그장인 리그가 있으면 ④ 대기 중인 참가 신청 수(GROUP BY, T4-6)가 하나 더.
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
        // 대기 중인 참가 신청 수는 내가 리그장인 리그만 (T4-6, "참가 신청 N" 배지)
        List<Long> ownedIds = leagues.stream().filter(league -> league.isOwnedBy(userId)).map(League::getId).toList();
        Map<Long, Long> requestCounts = ownedIds.isEmpty() ? Map.of()
                : joinRequestRepository.countByLeagueIds(ownedIds).stream()
                        .collect(Collectors.toMap(JoinRequestCount::leagueId, JoinRequestCount::requestCount));

        return leagues.stream()
                .map(league -> new LeagueSummaryResponse(
                        league.getId(),
                        league.getName(),
                        league.getRankingMode(),
                        league.getVisibility(),
                        league.getJoinPolicy(),
                        league.isOwnedBy(userId),
                        memberCounts.getOrDefault(league.getId(), 0L),
                        playerCounts.getOrDefault(league.getId(), 0L),
                        requestCounts.getOrDefault(league.getId(), 0L)))
                .toList();
    }

    /**
     * 리그 상세: 리그 멤버, 또는 공개 리그면 로그인한 누구나 볼 수 있다(T4-5, 읽기 전용).
     * 없는 리그는 404(LEAGUE_NOT_FOUND), 비공개 리그의 멤버가 아니면 403(NOT_LEAGUE_MEMBER) (명세 §8.2, §8.5).
     * 멤버가 아니면 isMember=false이고 초대 코드는 비운다.
     */
    public LeagueDetailResponse getLeague(Long userId, Long leagueId) {
        League league = leagueAccessChecker.requireViewable(userId, leagueId);
        boolean isMember = leagueUserRepository.existsByLeagueIdAndUserId(leagueId, userId);

        return toDetailResponse(league, userId, isMember);
    }

    /** 리그 상세 응답 (상세 API와 참가 API가 같은 모양을 쓴다, 명세 §8.2). 초대 코드는 멤버에게만 */
    private LeagueDetailResponse toDetailResponse(League league, Long userId, boolean isMember) {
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
                league.getJoinPolicy(),
                isMember ? league.getInviteCode() : null,
                league.isOwnedBy(userId),
                isMember,
                leagueUserRepository.countByLeagueId(league.getId()),
                players,
                !isMember && joinRequestRepository.existsByLeagueIdAndUserId(league.getId(), userId));
    }

    /**
     * 리그 멤버 목록 (T4-6 멤버 카드): 리그장을 맨 위에, 나머지는 참가한 순서. 닉네임만(이메일 없음).
     * 멤버만 볼 수 있다: 공개 리그를 둘러보는 사람도 403(NOT_LEAGUE_MEMBER) — 모르는 사람에게 닉네임 목록까지 보일 필요는 없다.
     * 없는 리그 404.
     */
    public List<LeagueMemberResponse> getMembers(Long userId, Long leagueId) {
        League league = findLeague(leagueId);
        if (!leagueUserRepository.existsByLeagueIdAndUserId(leagueId, userId)) {
            throw new BusinessException(ErrorCode.NOT_LEAGUE_MEMBER);
        }
        return leagueUserRepository.findAllWithUserByLeagueId(leagueId).stream()
                .sorted(java.util.Comparator.comparing((LeagueUser lu) -> !league.isOwnedBy(lu.getUser().getId())))
                .map(lu -> new LeagueMemberResponse(lu.getUser().getId(), lu.getUser().getNickname(),
                        league.isOwnedBy(lu.getUser().getId()), lu.getJoinedAt()))
                .toList();
    }

    /** 이 회원이 이 리그에 남겨 둔 참가 신청이 있으면 지운다 (멤버가 되었으므로) */
    private void removePendingRequest(Long leagueId, Long userId) {
        joinRequestRepository.findByLeagueIdAndUserId(leagueId, userId)
                .ifPresent(joinRequestRepository::delete);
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

        // 참가 방식이 빠진 요청(T4-6 이전 모양)은 지금 값을 그대로 둔다. 남아 있던 참가 신청은 방식을 바꿔도 그대로 두고 리그장이 처리한다
        league.updateSettings(request.name(), request.rankingMode(), request.visibility(),
                request.joinPolicy() != null ? request.joinPolicy() : league.getJoinPolicy());
        return toDetailResponse(league, userId, true);
    }

    /**
     * 리그 삭제: 리그장만 가능. 확정된 주 결과(T4-13) → 차단(T4-11) → 참가 신청(T4-6) → 등록 플레이어 기록(league_players) → 참가 회원 기록(league_users) → 리그 순서로 지운다.
     * (외래 키 때문에 리그를 먼저 지우면 실패한다. Player와 랭크 기록은 다른 리그에서 쓸 수 있으므로 남긴다)
     * 리그장이 아니면 멤버든 아니든 403(NOT_LEAGUE_OWNER).
     */
    @Transactional
    public void deleteLeague(Long userId, Long leagueId) {
        League league = findLeague(leagueId);
        if (!league.isOwnedBy(userId)) {
            throw new BusinessException(ErrorCode.NOT_LEAGUE_OWNER);
        }

        weeklyResultService.deleteAllForLeague(leagueId);
        leagueBanService.deleteAllForLeague(leagueId);
        joinRequestRepository.deleteAllByLeagueId(leagueId);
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
