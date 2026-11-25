package io.github.limjunhee.lpranking.league.entity;

/**
 * 리그 공개 여부 (T4-4). 리그를 만들 때 고르고, 리그장이 나중에 바꿀 수 있다.
 * - PRIVATE: 초대 코드로만 참가 (원래 방식, 기본값)
 * - PUBLIC: "리그 찾기"에 보이고 멤버가 아니어도 순위표를 볼 수 있다 (목록·열람·바로 참가는 T4-5)
 */
public enum LeagueVisibility {
    PRIVATE,
    PUBLIC
}
