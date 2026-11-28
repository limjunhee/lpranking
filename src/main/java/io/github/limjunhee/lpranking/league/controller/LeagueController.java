package io.github.limjunhee.lpranking.league.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.limjunhee.lpranking.league.dto.InviteCodeResponse;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateResponse;
import io.github.limjunhee.lpranking.league.dto.LeagueDetailResponse;
import io.github.limjunhee.lpranking.league.dto.LeagueJoinRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueMemberResponse;
import io.github.limjunhee.lpranking.league.dto.LeagueSettingsRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueSummaryResponse;
import io.github.limjunhee.lpranking.league.dto.OwnerTransferRequest;
import io.github.limjunhee.lpranking.league.dto.PublicLeaguePageResponse;
import io.github.limjunhee.lpranking.league.service.LeagueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

/**
 * 리그 API (명세 §8.2). 모두 로그인이 필요하다 (SecurityConfig의 anyRequest().authenticated()).
 * 컨트롤러는 로그인한 사용자 id와 요청을 서비스에 넘기기만 하고, 권한 검사는 서비스가 한다.
 */
@Tag(name = "리그", description = "리그 생성, 초대 코드로 참가, 내 리그 목록, 리그 상세, 리그 설정, 리그 삭제, 리그 찾기(공개 리그), 공개 리그 바로 참가, 리그 나가기")
@RestController
@RequestMapping("/api/leagues")
@RequiredArgsConstructor
public class LeagueController {

    private final LeagueService leagueService;

    @Operation(summary = "리그 생성", description = "만든 사람이 리그장이 된다. 한 사람이 리그장인 리그는 최대 5개. "
            + "rankingMode(WEEKLY_GAIN·TIER)와 visibility(PRIVATE·PUBLIC)를 보내지 않으면 WEEKLY_GAIN·PRIVATE.")
    @PostMapping
    public ResponseEntity<LeagueCreateResponse> createLeague(
            @AuthenticationPrincipal Long userId, @Valid @RequestBody LeagueCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(leagueService.createLeague(userId, request));
    }

    @Operation(summary = "초대 코드로 참가",
            description = "응답은 리그 상세와 같다. 앞뒤 공백과 소문자는 정리해서 찾는다. 없는 코드 404, 이미 참가한 리그 409.")
    @PostMapping("/join")
    public ResponseEntity<LeagueDetailResponse> joinLeague(
            @AuthenticationPrincipal Long userId, @Valid @RequestBody LeagueJoinRequest request) {
        return ResponseEntity.ok(leagueService.joinLeague(userId, request));
    }

    @Operation(summary = "리그 찾기 (공개 리그 목록)",
            description = "공개 리그를 최신순으로 한 페이지 20개. q: 이름 검색(포함, 대소문자 무시, 30자까지), page: 0부터. "
                    + "joined는 내가 이미 참가했는지.")
    @GetMapping("/public")
    public ResponseEntity<PublicLeaguePageResponse> getPublicLeagues(
            @AuthenticationPrincipal Long userId,
            @RequestParam(required = false) @Size(max = 30) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page) {
        return ResponseEntity.ok(leagueService.getPublicLeagues(userId, q, page));
    }

    @Operation(summary = "공개 리그 바로 참가",
            description = "초대 코드 없이 참가한다. 공개 리그만(비공개 403 LEAGUE_NOT_PUBLIC), 승인 후 참가 리그 403 JOIN_APPROVAL_REQUIRED, "
                    + "이미 멤버 409. 응답은 리그 상세.")
    @PostMapping("/{leagueId}/join")
    public ResponseEntity<LeagueDetailResponse> joinPublicLeague(
            @AuthenticationPrincipal Long userId, @PathVariable Long leagueId) {
        return ResponseEntity.ok(leagueService.joinPublicLeague(userId, leagueId));
    }

    @Operation(summary = "리그 멤버 목록",
            description = "멤버만 볼 수 있다(공개 리그를 둘러보는 사람도 403). 리그장이 맨 위, 나머지는 참가한 순서. 닉네임만.")
    @GetMapping("/{leagueId}/members")
    public ResponseEntity<List<LeagueMemberResponse>> getMembers(
            @AuthenticationPrincipal Long userId, @PathVariable Long leagueId) {
        return ResponseEntity.ok(leagueService.getMembers(userId, leagueId));
    }

    @Operation(summary = "리그 나가기",
            description = "멤버가 스스로 나간다. 리그장은 나갈 수 없다(400 OWNER_CANNOT_LEAVE). 등록한 Riot ID는 리그에 남는다.")
    @DeleteMapping("/{leagueId}/members/me")
    public ResponseEntity<Void> leaveLeague(@AuthenticationPrincipal Long userId, @PathVariable Long leagueId) {
        leagueService.leaveLeague(userId, leagueId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "초대 코드 새로 만들기",
            description = "리그장만. 예전 코드는 바로 쓸 수 없게 된다(입력하면 404 INVALID_INVITE_CODE). 이미 들어온 멤버는 그대로")
    @PostMapping("/{leagueId}/invite-code")
    public ResponseEntity<InviteCodeResponse> regenerateInviteCode(@AuthenticationPrincipal Long userId,
                                                                   @PathVariable Long leagueId) {
        return ResponseEntity.ok(leagueService.regenerateInviteCode(userId, leagueId));
    }

    @Operation(summary = "리그장 넘기기",
            description = "리그장만. 받는 사람은 이 리그의 멤버여야 한다(아니면 404 MEMBER_NOT_FOUND). 자기 자신 400 ALREADY_OWNER, "
                    + "받는 사람이 이미 리그 5개의 리그장이면 400 TRANSFER_TARGET_LEAGUE_LIMIT. 예전 리그장은 일반 멤버로 남는다.")
    @PutMapping("/{leagueId}/owner")
    public ResponseEntity<Void> transferOwnership(@AuthenticationPrincipal Long userId, @PathVariable Long leagueId,
                                                  @Valid @RequestBody OwnerTransferRequest request) {
        leagueService.transferOwnership(userId, leagueId, request.userId());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "멤버 내보내기",
            description = "리그장만. 리그장 자신은 내보낼 수 없다(400 CANNOT_KICK_OWNER), 멤버가 아니면 404 MEMBER_NOT_FOUND. "
                    + "그 사람이 등록한 Riot ID는 리그에 남는다. ban=true면 차단까지 걸어 해제 전까지 다시 참가할 수 없다(T4-11).")
    @DeleteMapping("/{leagueId}/members/{memberUserId}")
    public ResponseEntity<Void> kickMember(@AuthenticationPrincipal Long userId, @PathVariable Long leagueId,
                                           @PathVariable Long memberUserId,
                                           @RequestParam(defaultValue = "false") boolean ban) {
        leagueService.kickMember(userId, leagueId, memberUserId, ban);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "내 리그 목록", description = "내가 참가한 리그 (리그장인 리그 포함)")
    @GetMapping
    public ResponseEntity<List<LeagueSummaryResponse>> getMyLeagues(@AuthenticationPrincipal Long userId) {
        return ResponseEntity.ok(leagueService.getMyLeagues(userId));
    }

    @Operation(summary = "리그 상세",
            description = "리그 멤버, 또는 공개 리그면 누구나 볼 수 있다. 멤버가 아니면 isMember=false, 초대 코드는 null.")
    @GetMapping("/{leagueId}")
    public ResponseEntity<LeagueDetailResponse> getLeague(
            @AuthenticationPrincipal Long userId, @PathVariable Long leagueId) {
        return ResponseEntity.ok(leagueService.getLeague(userId, leagueId));
    }

    @Operation(summary = "리그 설정 변경", description = "리그장만 할 수 있다. 이름·랭킹 방식·공개 여부를 모두 보낸다. 응답은 리그 상세.")
    @PutMapping("/{leagueId}/settings")
    public ResponseEntity<LeagueDetailResponse> updateSettings(
            @AuthenticationPrincipal Long userId, @PathVariable Long leagueId,
            @Valid @RequestBody LeagueSettingsRequest request) {
        return ResponseEntity.ok(leagueService.updateSettings(userId, leagueId, request));
    }

    @Operation(summary = "리그 삭제", description = "리그장만 할 수 있다.")
    @DeleteMapping("/{leagueId}")
    public ResponseEntity<Void> deleteLeague(@AuthenticationPrincipal Long userId, @PathVariable Long leagueId) {
        leagueService.deleteLeague(userId, leagueId);
        return ResponseEntity.noContent().build();
    }
}
