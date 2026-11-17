package io.github.limjunhee.lpranking.league.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.limjunhee.lpranking.league.dto.LeaguePlayerRegisterRequest;
import io.github.limjunhee.lpranking.league.dto.LeaguePlayerResponse;
import io.github.limjunhee.lpranking.league.service.LeaguePlayerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 리그 플레이어 API (명세 §8.3). 로그인이 필요하고, 권한 검사(멤버·리그장)는 서비스가 한다.
 */
@Tag(name = "플레이어", description = "리그에 Riot ID 등록, 등록 해제")
@RestController
@RequestMapping("/api/leagues/{leagueId}/players")
@RequiredArgsConstructor
public class LeaguePlayerController {

    private final LeaguePlayerService leaguePlayerService;

    @Operation(summary = "Riot ID 등록",
            description = "리그 멤버만 할 수 있다. 리그당 최대 20명. 표시 이름은 Riot이 돌려준 정확한 표기로 저장한다.")
    @PostMapping
    public ResponseEntity<LeaguePlayerResponse> registerPlayer(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long leagueId,
            @Valid @RequestBody LeaguePlayerRegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(leaguePlayerService.registerPlayer(userId, leagueId, request));
    }

    @Operation(summary = "등록 해제", description = "리그장만 할 수 있다. 플레이어의 랭크 기록은 남는다.")
    @DeleteMapping("/{playerId}")
    public ResponseEntity<Void> removePlayer(
            @AuthenticationPrincipal Long userId, @PathVariable Long leagueId, @PathVariable Long playerId) {
        leaguePlayerService.removePlayer(userId, leagueId, playerId);
        return ResponseEntity.noContent().build();
    }
}
