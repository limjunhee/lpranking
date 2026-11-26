package io.github.limjunhee.lpranking.league.service;

import org.springframework.stereotype.Component;

import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueUserRepository;

/**
 * 리그를 "볼 수 있는지" 검사 (T4-5). 리그 상세·주간 랭킹·점수 이력이 같은 규칙을 쓴다.
 * - 리그 멤버면 볼 수 있다 (원래 규칙)
 * - 공개 리그(PUBLIC)면 멤버가 아니어도 로그인한 누구나 **읽기만** 할 수 있다
 * - 그 밖에는 403 NOT_LEAGUE_MEMBER, 없는 리그는 404 LEAGUE_NOT_FOUND
 * 등록·삭제·설정 같은 "바꾸는" 일은 여기서 허락하지 않는다. 각 서비스가 멤버·리그장인지 따로 확인한다.
 */
@Component
public class LeagueAccessChecker {

    private final LeagueRepository leagueRepository;
    private final LeagueUserRepository leagueUserRepository;

    public LeagueAccessChecker(LeagueRepository leagueRepository, LeagueUserRepository leagueUserRepository) {
        this.leagueRepository = leagueRepository;
        this.leagueUserRepository = leagueUserRepository;
    }

    /** 볼 수 있으면 리그를 돌려주고, 아니면 404·403을 던진다 */
    public League requireViewable(Long userId, Long leagueId) {
        League league = leagueRepository.findById(leagueId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LEAGUE_NOT_FOUND));
        if (!league.isPublic() && !leagueUserRepository.existsByLeagueIdAndUserId(leagueId, userId)) {
            throw new BusinessException(ErrorCode.NOT_LEAGUE_MEMBER);
        }
        return league;
    }
}
