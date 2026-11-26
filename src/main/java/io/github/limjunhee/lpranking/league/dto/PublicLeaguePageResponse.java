package io.github.limjunhee.lpranking.league.dto;

import java.util.List;

/**
 * 리그 찾기 목록 한 페이지 (T4-5).
 * Spring의 Page 객체를 그대로 JSON으로 내보내지 않는다: 모양이 라이브러리 버전에 따라 바뀔 수 있어서
 * 화면에 필요한 값만 담은 고정된 모양을 쓴다. page는 0부터.
 */
public record PublicLeaguePageResponse(
        List<PublicLeagueResponse> leagues,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}
