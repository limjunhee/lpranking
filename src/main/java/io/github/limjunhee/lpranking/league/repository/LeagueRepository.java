package io.github.limjunhee.lpranking.league.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.entity.LeagueVisibility;

public interface LeagueRepository extends JpaRepository<League, Long> {

    /** 이 회원이 리그장인 리그 수 (생성 개수 제한 검사용, 명세 §8.2) */
    long countByOwnerId(Long ownerId);

    /** 초대 코드 중복 확인. 엔티티를 가져오지 않고 존재 여부만 묻는다. */
    boolean existsByInviteCode(String inviteCode);

    /** 초대 코드로 리그 찾기 (참가 API, 명세 §8.2). invite_code는 UNIQUE라 많아야 하나다. */
    Optional<League> findByInviteCode(String inviteCode);

    /**
     * 공개 리그 목록 (T4-5 리그 찾기). 이름에 namePattern이 들어간 리그를 pageable의 정렬·페이지대로.
     * - 리그장은 join fetch로 함께 가져온다(카드마다 리그장 닉네임, N+1 방지). 리그장은 한 명이라 페이지 나누기와 충돌하지 않는다
     * - namePattern은 서비스가 만든 LIKE 패턴(%검색어%)이고, 검색어 속 %·_·!는 앞에 '!'를 붙여 글자 그대로 찾는다.
     *   이스케이프 문자를 백슬래시로 하지 않은 이유: MySQL 문자열 안의 백슬래시는 따옴표를 감싸 버려 SQL이 깨진다
     * - 대소문자 구분 없음: DB 정렬 규칙(utf8mb4_unicode_ci)이 이미 구분하지 않지만, 규칙이 바뀌어도 같도록 lower()로 맞춘다
     */
    @Query(value = "select l from League l join fetch l.owner"
            + " where l.visibility = :visibility and lower(l.name) like lower(:namePattern) escape '!'",
            countQuery = "select count(l) from League l"
                    + " where l.visibility = :visibility and lower(l.name) like lower(:namePattern) escape '!'")
    Page<League> findAllByVisibilityAndNameLike(@Param("visibility") LeagueVisibility visibility,
            @Param("namePattern") String namePattern, Pageable pageable);
}
