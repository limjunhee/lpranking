package io.github.limjunhee.lpranking.player.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import io.github.limjunhee.lpranking.player.entity.Player;

public interface PlayerRepository extends JpaRepository<Player, Long> {

    /** 같은 Riot 계정이 이미 저장돼 있는지 찾는다. 있으면 새로 만들지 않고 재사용한다 (명세 §6.4) */
    Optional<Player> findByPuuid(String puuid);
}
