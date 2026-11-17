package io.github.limjunhee.lpranking.league.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import io.github.limjunhee.lpranking.league.entity.League;

public interface LeagueRepository extends JpaRepository<League, Long> {

    /** 이 회원이 리그장인 리그 수 (생성 개수 제한 검사용, 명세 §8.2) */
    long countByOwnerId(Long ownerId);

    /** 초대 코드 중복 확인. 엔티티를 가져오지 않고 존재 여부만 묻는다. */
    boolean existsByInviteCode(String inviteCode);

    /** 초대 코드로 리그 찾기 (참가 API, 명세 §8.2). invite_code는 UNIQUE라 많아야 하나다. */
    Optional<League> findByInviteCode(String inviteCode);
}
