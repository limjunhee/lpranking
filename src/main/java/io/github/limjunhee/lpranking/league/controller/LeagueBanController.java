package io.github.limjunhee.lpranking.league.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.limjunhee.lpranking.league.dto.LeagueBanResponse;
import io.github.limjunhee.lpranking.league.service.LeagueBanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * 리그 차단 목록·해제 (T4-11, 리그장만). 차단은 멤버 내보내기(DELETE /members/{userId}?ban=true)에서 건다.
 */
@Tag(name = "리그 차단", description = "(리그장) 차단 목록·해제. 차단은 멤버 내보내기의 ban=true로")
@RestController
@RequestMapping("/api/leagues/{leagueId}/bans")
public class LeagueBanController {

    private final LeagueBanService leagueBanService;

    public LeagueBanController(LeagueBanService leagueBanService) {
        this.leagueBanService = leagueBanService;
    }

    @Operation(summary = "차단 목록", description = "리그장만. 먼저 차단한 순서, 닉네임만")
    @GetMapping
    public ResponseEntity<List<LeagueBanResponse>> list(@AuthenticationPrincipal Long userId, @PathVariable Long leagueId) {
        return ResponseEntity.ok(leagueBanService.list(userId, leagueId));
    }

    @Operation(summary = "차단 해제", description = "리그장만. 차단된 적이 없으면 404 BAN_NOT_FOUND. 해제하면 다시 참가할 수 있다")
    @DeleteMapping("/{memberUserId}")
    public ResponseEntity<Void> unban(@AuthenticationPrincipal Long userId, @PathVariable Long leagueId,
                                      @PathVariable Long memberUserId) {
        leagueBanService.unban(userId, leagueId, memberUserId);
        return ResponseEntity.noContent().build();
    }
}
