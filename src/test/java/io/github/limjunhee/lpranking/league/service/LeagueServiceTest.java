package io.github.limjunhee.lpranking.league.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueUserRepository;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;
import jakarta.persistence.EntityManager;

/**
 * 리그 서비스 테스트 (명세 §8.2). 테스트 DB(lpranking_test)를 실제로 쓰고, 테스트마다 롤백한다.
 *
 * 초대 코드 참가 API는 T1-5라서, "일반 멤버" 상황은 LeagueUser를 MEMBER로 직접 저장해서 만든다.
 */
@SpringBootTest
@Transactional
class LeagueServiceTest {

    @Autowired
    private LeagueService leagueService;
    @Autowired
    private LeagueRepository leagueRepository;
    @Autowired
    private LeagueUserRepository leagueUserRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private EntityManager entityManager;

    private User owner;
    private User member;
    private User outsider;

    @BeforeEach
    void setUp() {
        owner = saveUser("owner@example.com", "리그장");
        member = saveUser("member@example.com", "멤버");
        outsider = saveUser("outsider@example.com", "외부인");
    }

    private User saveUser(String email, String nickname) {
        // 리그 테스트에서는 비밀번호를 쓰지 않으므로 해시 자리에 아무 값이나 넣는다
        return userRepository.save(User.create(email, "not-used-in-league-test", nickname));
    }

    private LeagueCreateResponse createLeague(User user, String name) {
        return leagueService.createLeague(user.getId(), new LeagueCreateRequest(name));
    }

    /** T1-5(초대 코드 참가) 전이라, 멤버 참가 상태를 저장소로 직접 만든다 */
    private void joinAsMember(Long leagueId, User user) {
        League league = leagueRepository.findById(leagueId).orElseThrow();
        leagueUserRepository.save(LeagueUser.of(league, user, LeagueRole.MEMBER));
    }

    // ===== 생성 =====

    @Test
    @DisplayName("리그를 만들면 만든 사람이 OWNER로 등록되고, 8자리 초대 코드가 생긴다")
    void create_success() {
        LeagueCreateResponse response = createLeague(owner, "우리 동네 솔랭 리그");

        assertThat(response.id()).isNotNull();
        assertThat(response.name()).isEqualTo("우리 동네 솔랭 리그");
        assertThat(response.inviteCode()).matches("[A-Z0-9]{8}");
        assertThat(response.isOwner()).isTrue();
        assertThat(response.memberCount()).isEqualTo(1);
        assertThat(response.playerCount()).isZero();

        LeagueUser ownerEntry = leagueUserRepository.findByLeagueIdAndUserId(response.id(), owner.getId()).orElseThrow();
        assertThat(ownerEntry.getRole()).isEqualTo(LeagueRole.OWNER);
        assertThat(ownerEntry.getJoinedAt()).isNotNull();
    }

    @Test
    @DisplayName("리그장인 리그가 이미 5개면 6번째는 LEAGUE_LIMIT_EXCEEDED")
    void create_limitExceeded() {
        for (int i = 1; i <= 5; i++) {
            createLeague(owner, "리그 " + i);
        }

        assertThatThrownBy(() -> createLeague(owner, "리그 6"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_LIMIT_EXCEEDED);

        // 다른 사람의 제한에는 영향이 없다
        assertThat(createLeague(member, "멤버의 리그").id()).isNotNull();
    }

    // ===== 내 리그 목록 =====

    @Test
    @DisplayName("내 리그 목록에는 내가 만든 리그와 멤버로 참가한 리그만, 참가한 순서대로 나온다")
    void myLeagues() {
        LeagueCreateResponse ownedByMe = createLeague(owner, "내가 만든 리그");
        LeagueCreateResponse joined = createLeague(member, "참가한 리그");
        joinAsMember(joined.id(), owner);
        createLeague(outsider, "상관없는 리그");

        List<LeagueSummaryResponse> leagues = leagueService.getMyLeagues(owner.getId());

        assertThat(leagues)
                .extracting(LeagueSummaryResponse::name, LeagueSummaryResponse::isOwner,
                        LeagueSummaryResponse::memberCount, LeagueSummaryResponse::playerCount)
                .containsExactly(
                        tuple("내가 만든 리그", true, 1L, 0L),
                        tuple("참가한 리그", false, 2L, 0L));
        assertThat(leagues.getFirst().id()).isEqualTo(ownedByMe.id());
    }

    @Test
    @DisplayName("참가한 리그가 없으면 빈 목록")
    void myLeagues_empty() {
        assertThat(leagueService.getMyLeagues(outsider.getId())).isEmpty();
    }

    // ===== 상세 =====

    @Test
    @DisplayName("리그 멤버는 상세를 볼 수 있다. 리그장 여부와 회원 수가 맞고, 플레이어는 아직 빈 목록이다")
    void detail_member() {
        LeagueCreateResponse created = createLeague(owner, "우리 리그");
        joinAsMember(created.id(), member);

        LeagueDetailResponse asOwner = leagueService.getLeague(owner.getId(), created.id());
        LeagueDetailResponse asMember = leagueService.getLeague(member.getId(), created.id());

        assertThat(asOwner.isOwner()).isTrue();
        assertThat(asMember.isOwner()).isFalse();
        assertThat(asMember.inviteCode()).isEqualTo(created.inviteCode());
        assertThat(asMember.memberCount()).isEqualTo(2);
        assertThat(asMember.players()).isEmpty();
    }

    @Test
    @DisplayName("리그 멤버가 아니면 상세를 볼 수 없다 (NOT_LEAGUE_MEMBER)")
    void detail_notMember() {
        LeagueCreateResponse created = createLeague(owner, "우리 리그");

        assertThatThrownBy(() -> leagueService.getLeague(outsider.getId(), created.id()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_MEMBER);
    }

    @Test
    @DisplayName("없는 리그는 LEAGUE_NOT_FOUND")
    void detail_notFound() {
        assertThatThrownBy(() -> leagueService.getLeague(owner.getId(), Long.MAX_VALUE))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_NOT_FOUND);
    }

    // ===== 삭제 =====

    @Test
    @DisplayName("리그장이 리그를 삭제하면 리그와 참가 회원 기록이 모두 지워진다")
    void delete_byOwner() {
        LeagueCreateResponse created = createLeague(owner, "우리 리그");
        joinAsMember(created.id(), member);

        leagueService.deleteLeague(owner.getId(), created.id());
        // DELETE를 DB에 반영하고, 1차 캐시를 비워서 DB에서 다시 읽게 한다
        entityManager.flush();
        entityManager.clear();

        assertThat(leagueRepository.findById(created.id())).isEmpty();
        assertThat(leagueUserRepository.countByLeagueId(created.id())).isZero();
        // 회원은 지워지지 않는다
        assertThat(userRepository.findById(member.getId())).isPresent();
    }

    @Test
    @DisplayName("리그장이 아니면 멤버여도 삭제할 수 없다 (NOT_LEAGUE_OWNER), 리그는 그대로 남는다")
    void delete_byMember() {
        LeagueCreateResponse created = createLeague(owner, "우리 리그");
        joinAsMember(created.id(), member);

        assertThatThrownBy(() -> leagueService.deleteLeague(member.getId(), created.id()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> leagueService.deleteLeague(outsider.getId(), created.id()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);

        assertThat(leagueRepository.findById(created.id())).isPresent();
    }
}
