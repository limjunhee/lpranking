package io.github.limjunhee.lpranking.league.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.limjunhee.lpranking.league.dto.JoinRequestResponse;
import io.github.limjunhee.lpranking.league.service.JoinRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * 공개 리그 참가 신청 API (T4-6, "승인 후 참가" 리그). 모두 로그인 필요. 권한 검사는 서비스가 한다.
 */
@Tag(name = "참가 신청", description = "승인 후 참가 공개 리그: 신청, 취소, (리그장) 목록·승인·거절")
@RestController
@RequestMapping("/api/leagues/{leagueId}/join-requests")
public class JoinRequestController {

    private final JoinRequestService joinRequestService;

    public JoinRequestController(JoinRequestService joinRequestService) {
        this.joinRequestService = joinRequestService;
    }

    @Operation(summary = "참가 신청",
            description = "승인 후 참가 공개 리그만. 비공개 403, 바로 참가 리그 400, 이미 멤버·이미 신청 409.")
    @PostMapping
    public ResponseEntity<JoinRequestResponse> request(@AuthenticationPrincipal Long userId, @PathVariable Long leagueId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(joinRequestService.request(userId, leagueId));
    }

    @Operation(summary = "내 참가 신청 취소", description = "신청이 없으면 404.")
    @DeleteMapping("/me")
    public ResponseEntity<Void> cancel(@AuthenticationPrincipal Long userId, @PathVariable Long leagueId) {
        joinRequestService.cancel(userId, leagueId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "대기 중인 참가 신청 목록", description = "리그장만. 먼저 신청한 순서.")
    @GetMapping
    public ResponseEntity<List<JoinRequestResponse>> list(@AuthenticationPrincipal Long userId, @PathVariable Long leagueId) {
        return ResponseEntity.ok(joinRequestService.list(userId, leagueId));
    }

    @Operation(summary = "참가 신청 승인", description = "리그장만. 신청자가 멤버가 된다.")
    @PostMapping("/{requestId}/approve")
    public ResponseEntity<Void> approve(@AuthenticationPrincipal Long userId, @PathVariable Long leagueId,
            @PathVariable Long requestId) {
        joinRequestService.approve(userId, leagueId, requestId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "참가 신청 거절", description = "리그장만. 신청이 지워지고 신청자는 다시 신청할 수 있다.")
    @DeleteMapping("/{requestId}")
    public ResponseEntity<Void> reject(@AuthenticationPrincipal Long userId, @PathVariable Long leagueId,
            @PathVariable Long requestId) {
        joinRequestService.reject(userId, leagueId, requestId);
        return ResponseEntity.noContent().build();
    }
}
