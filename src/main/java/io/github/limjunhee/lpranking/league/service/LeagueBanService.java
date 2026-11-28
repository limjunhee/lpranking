package io.github.limjunhee.lpranking.league.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.dto.LeagueBanResponse;
import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.entity.LeagueBan;
import io.github.limjunhee.lpranking.league.repository.LeagueBanRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.user.entity.User;

/**
 * 리그 차단 (T4-11).
 * - 차단은 리그장이 멤버를 내보낼 때만 건다(LeagueService.kickMember의 ban=true). 참가 신청자 차단은 아직 없음(사용자 결정)
 * - 들어오는 길 세 곳(초대 코드, 바로 참가, 참가 신청)이 모두 requireNotBanned를 부른다
 * - 목록·해제는 리그장만
 */
@Service
@Transactional(readOnly = true)
public class LeagueBanService {

    private final LeagueRepository leagueRepository;
    private final LeagueBanRepository leagueBanRepository;

    public LeagueBanService(LeagueRepository leagueRepository, LeagueBanRepository leagueBanRepository) {
        this.leagueRepository = leagueRepository;
        this.leagueBanRepository = leagueBanRepository;
    }

    /** 차단된 회원이면 403(BANNED_FROM_LEAGUE). 차단 사실은 직접 말하지 않는다 */
    public void requireNotBanned(Long leagueId, Long userId) {
        if (leagueBanRepository.existsByLeagueIdAndUserId(leagueId, userId)) {
            throw new BusinessException(ErrorCode.BANNED_FROM_LEAGUE);
        }
    }

    /** 차단을 건다. 이미 차단돼 있으면 그대로 둔다(한 줄만) */
    @Transactional
    public void ban(League league, User user) {
        if (!leagueBanRepository.existsByLeagueIdAndUserId(league.getId(), user.getId())) {
            leagueBanRepository.save(LeagueBan.of(league, user));
        }
    }

    /** 리그를 지우기 전에 차단 기록을 지운다 */
    @Transactional
    public void deleteAllForLeague(Long leagueId) {
        leagueBanRepository.deleteAllByLeagueId(leagueId);
    }

    /** 차단 목록 (리그장만): 먼저 차단한 순서. 없는 리그 404, 리그장이 아니면 403 */
    public List<LeagueBanResponse> list(Long userId, Long leagueId) {
        requireOwner(userId, leagueId);
        return leagueBanRepository.findAllWithUserByLeagueId(leagueId).stream()
                .map(ban -> new LeagueBanResponse(ban.getUser().getId(), ban.getUser().getNickname(), ban.getBannedAt()))
                .toList();
    }

    /** 차단 해제 (리그장만). 차단된 적이 없으면 404(BAN_NOT_FOUND). 해제하면 다시 참가할 수 있다 */
    @Transactional
    public void unban(Long userId, Long leagueId, Long targetUserId) {
        requireOwner(userId, leagueId);
        LeagueBan ban = leagueBanRepository.findByLeagueIdAndUserId(leagueId, targetUserId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BAN_NOT_FOUND));
        leagueBanRepository.delete(ban);
    }

    private void requireOwner(Long userId, Long leagueId) {
        League league = leagueRepository.findById(leagueId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LEAGUE_NOT_FOUND));
        if (!league.isOwnedBy(userId)) {
            throw new BusinessException(ErrorCode.NOT_LEAGUE_OWNER);
        }
    }
}
