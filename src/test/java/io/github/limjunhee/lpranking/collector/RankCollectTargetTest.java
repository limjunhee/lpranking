package io.github.limjunhee.lpranking.collector;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.entity.LeaguePlayer;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.repository.PlayerRepository;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 수집 대상 조회 테스트 (명세 §7.3 "어떤 리그에든 등록된 플레이어 목록을 중복 없이"). 테스트 DB를 쓴다.
 * 테스트 설정은 lpranking.collector.enabled=false라서 앱 전체를 띄워도 수집기가 돌지 않는다는 것도 함께 확인한다.
 */
@SpringBootTest
@Transactional
class RankCollectTargetTest {

    @Autowired
    private LeaguePlayerRepository leaguePlayerRepository;
    @Autowired
    private LeagueRepository leagueRepository;
    @Autowired
    private PlayerRepository playerRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("수집 대상은 어떤 리그에든 등록된 플레이어를 중복 없이 id 순서로. 어느 리그에도 없는 플레이어는 빠진다")
    void distinctRegisteredPlayers() {
        User owner = userRepository.save(User.create("owner@example.com", "not-used", "리그장"));
        League leagueA = leagueRepository.save(League.create("A 리그", "AAAAAAAA", owner));
        League leagueB = leagueRepository.save(League.create("B 리그", "BBBBBBBB", owner));
        Player onlyA = playerRepository.save(Player.create("puuid-1", "하나", "KR1"));
        Player both = playerRepository.save(Player.create("puuid-2", "둘", "KR1"));
        Player onlyB = playerRepository.save(Player.create("puuid-3", "셋", "KR1"));
        playerRepository.save(Player.create("puuid-4", "등록해제됨", "KR1"));
        leaguePlayerRepository.save(LeaguePlayer.of(leagueB, onlyB, owner));
        leaguePlayerRepository.save(LeaguePlayer.of(leagueA, both, owner));
        leaguePlayerRepository.save(LeaguePlayer.of(leagueB, both, owner));
        leaguePlayerRepository.save(LeaguePlayer.of(leagueA, onlyA, owner));

        assertThat(leaguePlayerRepository.findDistinctPlayerIds())
                .containsExactly(onlyA.getId(), both.getId(), onlyB.getId());
    }

    @Test
    @DisplayName("수집기가 꺼진 설정(테스트 기본값)에서는 스케줄러 빈이 없다")
    void schedulerDisabledInTests() {
        assertThat(context.getBeanProvider(RankCollectScheduler.class).getIfAvailable()).isNull();
    }
}
